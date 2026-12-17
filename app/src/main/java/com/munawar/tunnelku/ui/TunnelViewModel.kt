package com.munawar.tunnelku.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.munawar.tunnelku.data.TunnelEntity
import com.munawar.tunnelku.data.TunnelRepository
import com.munawar.tunnelku.vpn.VpnManager
import com.munawar.tunnelku.vpn.VpnStatus
import com.munawar.tunnelku.vpn.WgConf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TunnelUiState(
    val tunnels: List<TunnelEntity> = emptyList(),
    val busy: Boolean = false,
    val message: String? = null
)

class TunnelViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = TunnelRepository(app)

    private val _ui = MutableStateFlow(TunnelUiState())
    val ui: StateFlow<TunnelUiState> = _ui.asStateFlow()

    val vpnStatus: StateFlow<VpnStatus> = VpnManager.status

    init {
        VpnManager.init(app)
        viewModelScope.launch {
            try {
                repo.tunnels.collect { list -> _ui.update { it.copy(tunnels = list) } }
            } catch (t: Throwable) {
                post("Gagal memuat daftar tunnel: ${t.message ?: "-"}")
            }
        }
    }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    private fun post(msg: String) {
        _ui.update { it.copy(message = msg) }
    }

    // ---------- Impor ----------

    fun importFromText(text: String) {
        viewModelScope.launch {
            _ui.update { it.copy(busy = true) }
            try {
                saveImport(text, "Tunnel")
            } catch (t: Throwable) {
                post("Gagal menyimpan tunnel: ${t.message ?: "kesalahan tidak diketahui"}")
            } finally {
                _ui.update { it.copy(busy = false) }
            }
        }
    }

    fun importFromUri(uri: Uri) {
        viewModelScope.launch {
            _ui.update { it.copy(busy = true) }
            try {
                val ctx = getApplication<Application>()
                val displayName = displayNameOf(ctx, uri)
                val text = ctx.contentResolver.openInputStream(uri)?.use {
                    it.readBytes().toString(Charsets.UTF_8)
                }
                if (text.isNullOrBlank()) {
                    post("File tidak bisa dibaca atau kosong.")
                    return@launch
                }
                val fallback = displayName?.let { WgConf.nameFromFileName(it) } ?: "Tunnel"
                saveImport(text, fallback)
            } catch (t: Throwable) {
                post("Gagal membaca file: ${t.message ?: "kesalahan tidak diketahui"}")
            } finally {
                _ui.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun saveImport(rawText: String, fallbackName: String) {
        val error = WgConf.validate(rawText)
        if (error != null) {
            post(error)
            return
        }
        val baseName = (WgConf.friendlyName(rawText) ?: fallbackName).trim().ifEmpty { "Tunnel" }
        val existing = _ui.value.tunnels
        val name = uniqueName(baseName, existing)
        val makeActive = existing.none { it.isActive }
        repo.add(name = name, configText = rawText.trim() + "\n", makeActive = makeActive)
        post("Tunnel \"$name\" berhasil diimpor.")
    }

    private fun uniqueName(base: String, existing: List<TunnelEntity>): String {
        if (existing.none { it.name.equals(base, ignoreCase = true) }) return base
        var i = 2
        while (existing.any { it.name.equals("$base ($i)", ignoreCase = true) }) i++
        return "$base ($i)"
    }

    private fun displayNameOf(ctx: Application, uri: Uri): String? = try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    } catch (t: Throwable) {
        null
    }

    // ---------- Aksi daftar ----------

    fun setActive(id: Long) {
        viewModelScope.launch {
            try {
                repo.setActive(id)
                VpnManager.resetIfFailed()
                post("Tunnel aktif diperbarui.")
            } catch (t: Throwable) {
                post("Gagal memilih tunnel: ${t.message ?: "-"}")
            }
        }
    }

    fun rename(id: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) {
            post("Nama tunnel tidak boleh kosong.")
            return
        }
        viewModelScope.launch {
            try {
                repo.rename(id, clean)
                post("Nama tunnel diubah menjadi \"$clean\".")
            } catch (t: Throwable) {
                post("Gagal mengganti nama: ${t.message ?: "-"}")
            }
        }
    }

    fun delete(tunnel: TunnelEntity) {
        viewModelScope.launch {
            try {
                val st = vpnStatus.value
                val activeName = when (st) {
                    is VpnStatus.Connected -> st.tunnelName
                    is VpnStatus.Connecting -> st.tunnelName
                    else -> null
                }
                if (activeName == tunnel.name) {
                    VpnManager.disconnect()
                }
                repo.delete(tunnel.id)
                post("Tunnel \"${tunnel.name}\" dihapus.")
            } catch (t: Throwable) {
                post("Gagal menghapus tunnel: ${t.message ?: "-"}")
            }
        }
    }

    // ---------- Koneksi ----------

    val currentTunnel: TunnelEntity?
        get() = _ui.value.tunnels.firstOrNull { it.isActive } ?: _ui.value.tunnels.firstOrNull()

    fun toggleConnect() {
        val st = vpnStatus.value
        if (st is VpnStatus.Connected || st is VpnStatus.Connecting) {
            VpnManager.disconnect()
            return
        }
        val target = currentTunnel
        if (target == null) {
            post("Belum ada tunnel. Impor konfigurasi .conf dulu.")
            return
        }
        if (!target.isActive) {
            viewModelScope.launch {
                try {
                    repo.setActive(target.id)
                } catch (_: Throwable) {
                }
            }
        }
        VpnManager.connect(target)
    }

    fun disconnect() = VpnManager.disconnect()
}
