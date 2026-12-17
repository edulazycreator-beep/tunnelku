package com.munawar.tunnelku.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.munawar.tunnelku.MainActivity
import com.munawar.tunnelku.R

/** Foreground service agar koneksi VPN tidak dimatikan sistem. */
class VpnForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val name = intent?.getStringExtra(EXTRA_TUNNEL_NAME) ?: "Tunnel"
        return try {
            startForeground(NOTIF_ID, buildNotification(name))
            START_NOT_STICKY
        } catch (t: Throwable) {
            Log.e("VpnFgService", "startForeground gagal", t)
            stopSelf()
            START_NOT_STICKY
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "TunnelKu",
                    NotificationManager.IMPORTANCE_LOW
                )
                channel.description = "Status koneksi VPN TunnelKu"
                channel.setShowBadge(false)
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(name: String): Notification {
        val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(this, 1, openIntent, piFlags)

        val disconnectPi = PendingIntent.getBroadcast(
            this,
            2,
            Intent(this, VpnActionReceiver::class.java).setAction(ACTION_DISCONNECT),
            piFlags
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_vpn)
            .setContentTitle("TunnelKu tersambung")
            .setContentText(name)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPi)
            .addAction(0, "Putuskan", disconnectPi)
            .build()
    }

    companion object {
        const val EXTRA_TUNNEL_NAME = "tunnel_name"
        const val CHANNEL_ID = "TunnelKu"
        const val NOTIF_ID = 2001
        const val ACTION_DISCONNECT = "com.munawar.tunnelku.action.DISCONNECT"
    }
}

/** Menerima aksi tombol "Putuskan" dari notifikasi. */
class VpnActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action == VpnForegroundService.ACTION_DISCONNECT) {
            try {
                VpnManager.init(context)
                VpnManager.disconnect()
            } catch (t: Throwable) {
                Log.e("VpnActionReceiver", "gagal memutus", t)
            }
        }
    }
}
