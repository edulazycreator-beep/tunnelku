package com.munawar.tunnelku.vpn

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.munawar.tunnelku.data.TunnelEntity
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class VpnStats(
    val rx: Long = 0L,
    val tx: Long = 0L,
    val lastHandshake: Long = 0L
)

sealed interface VpnStatus {
    data object Disconnected : VpnStatus
    data class Connecting(val tunnelName: String) : VpnStatus
    data class Connected(val tunnelName: String, val stats: VpnStats = VpnStats()) : VpnStatus
    data class Failed(val message: String) : VpnStatus
}

/**
 * Pembungkus tunggal GoBackend WireGuard.
 * Semua operasi berat berjalan di Dispatchers.IO dan error selalu ditangkap.
 */
object VpnManager {

    private const val TAG = "VpnManager"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private var appContext: Context? = null
    private var backend: GoBackend? = null
    private var currentTunnel: WgTunnel? = null
    private var statsJob: Job? = null

    private val _status = MutableStateFlow<VpnStatus>(VpnStatus.Disconnected)
    val status: StateFlow<VpnStatus> = _status.asStateFlow()

    private class WgTunnel(private val tunnelName: String) : Tunnel {
        override fun getName(): String = tunnelName

        override fun onStateChange(newState: Tunnel.State?) {
            Log.d(TAG, "Tunnel $tunnelName state -> $newState")
            if (newState == Tunnel.State.DOWN && currentTunnel === this) {
                // VPN diputus sistem / izin dicabut / tunnel dihentikan dari luar.
                currentTunnel = null
                statsJob?.cancel()
                statsJob = null
                _status.value = VpnStatus.Disconnected
                appContext?.let { ctx -> runCatching { stopForeground(ctx) } }
            }
        }
    }

    /** Nama internal untuk GoBackend: hanya [a-zA-Z0-9_=+.-], maksimal 15 karakter. */
    private fun wgName(entity: TunnelEntity): String {
        val clean = entity.name.replace(Regex("[^a-zA-Z0-9_=+.-]"), "_").take(15)
        return clean.ifEmpty { "tunnel" }
    }

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (backend == null) {
            try {
                backend = GoBackend(ctx)
            } catch (t: Throwable) {
                Log.e(TAG, "Gagal membuat GoBackend", t)
            }
        }
    }

    fun connect(entity: TunnelEntity) {
        val ctx = appContext ?: return
        scope.launch {
            mutex.withLock {
                _status.value = VpnStatus.Connecting(entity.name)
                try {
                    val b = backend ?: GoBackend(ctx).also { backend = it }
                    val old = currentTunnel
                    if (old != null) {
                        currentTunnel = null
                        runCatching { b.setState(old, Tunnel.State.DOWN, null) }
                    }
                    statsJob?.cancel()
                    val tunnel = WgTunnel(wgName(entity))
                    val config = WgConf.buildConfig(entity.configText)
                    currentTunnel = tunnel
                    startForeground(ctx, entity.name, entity.id)
                    b.setState(tunnel, Tunnel.State.UP, config)
                    _status.value = VpnStatus.Connected(entity.name)
                    startStatsLoop(b, tunnel, entity.name)
                } catch (t: Throwable) {
                    Log.e(TAG, "connect gagal", t)
                    currentTunnel = null
                    _status.value = VpnStatus.Failed(friendlyError(t))
                    runCatching { stopForeground(ctx) }
                }
            }
        }
    }

    fun disconnect() {
        scope.launch {
            mutex.withLock {
                statsJob?.cancel()
                statsJob = null
                val b = backend
                val tunnel = currentTunnel
                if (b != null && tunnel != null) {
                    runCatching { b.setState(tunnel, Tunnel.State.DOWN, null) }
                }
                currentTunnel = null
                _status.value = VpnStatus.Disconnected
                appContext?.let { ctx -> runCatching { stopForeground(ctx) } }
            }
        }
    }

    /** Dipanggil saat tunnel dihapus / diganti agar status tidak nyangkut. */
    fun resetIfFailed() {
        if (_status.value is VpnStatus.Failed) _status.value = VpnStatus.Disconnected
    }

    private fun startStatsLoop(b: GoBackend, tunnel: Tunnel, name: String) {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive) {
                if (currentTunnel !== tunnel) break
                val stats = readStats(b, tunnel)
                _status.value = VpnStatus.Connected(name, stats)
                delay(1500L)
            }
        }
    }

    /** Statistik dibaca via refleksi agar tahan terhadap perbedaan tipe kunci Peer antar versi library. */
    private fun readStats(b: GoBackend, tunnel: Tunnel): VpnStats {
        return try {
            val getStatistics = b.javaClass.getMethod("getStatistics", Tunnel::class.java)
            val statistics = getStatistics.invoke(b, tunnel) ?: return VpnStats()
            val peers = statistics.javaClass.methods
                .firstOrNull { it.name == "getPeers" }
                ?.invoke(statistics) as? Map<*, *> ?: return VpnStats()
            var rx = 0L
            var tx = 0L
            var handshake = 0L
            for (value in peers.values) {
                if (value == null) continue
                rx += longOf(value, "getRxBytes")
                tx += longOf(value, "getTxBytes")
                handshake = maxOf(handshake, longOf(value, "getLastHandshakeTime"))
            }
            VpnStats(rx = rx, tx = tx, lastHandshake = handshake)
        } catch (t: Throwable) {
            Log.w(TAG, "readStats gagal: ${t.message}")
            VpnStats()
        }
    }

    private fun longOf(target: Any, methodName: String): Long {
        return try {
            val method = target.javaClass.methods.firstOrNull { it.name == methodName } ?: return 0L
            val value = method.invoke(target) ?: return 0L
            when (value) {
                is Number -> value.toLong()
                else -> {
                    // java.time.Instant (getLastHandshakeTime versi baru) atau Duration
                    val epochMillis = runCatching {
                        value.javaClass.getMethod("toEpochMilli").invoke(value) as? Number
                    }.getOrNull()
                    if (epochMillis != null) return epochMillis.toLong()
                    val seconds = runCatching {
                        value.javaClass.getMethod("getSeconds").invoke(value) as? Number
                    }.getOrNull()
                    seconds?.toLong()?.times(1000L) ?: 0L
                }
            }
        } catch (t: Throwable) {
            0L
        }
    }

    private fun friendlyError(t: Throwable): String {
        val raw = (t.message ?: t.javaClass.simpleName).trim()
        val lower = raw.lowercase()
        return when {
            lower.contains("prepare") -> "Izin VPN belum diberikan. Tekan Connect lalu izinkan."
            lower.contains("bad config") || lower.contains("unable to parse") -> "Konfigurasi tidak valid: $raw"
            lower.contains("permission") -> "Aplikasi tidak punya izin VPN: $raw"
            raw.isEmpty() -> "Gagal menyambung."
            else -> raw
        }
    }

    private fun startForeground(ctx: Context, name: String, id: Long) {
        try {
            val intent = Intent(ctx, VpnForegroundService::class.java)
                .putExtra(VpnForegroundService.EXTRA_TUNNEL_NAME, name)
            ContextCompat.startForegroundService(ctx, intent)
        } catch (t: Throwable) {
            Log.w(TAG, "startForeground gagal: ${t.message}")
        }
    }

    private fun stopForeground(ctx: Context) {
        try {
            ctx.stopService(Intent(ctx, VpnForegroundService::class.java))
        } catch (t: Throwable) {
            Log.w(TAG, "stopForeground gagal: ${t.message}")
        }
    }
}
