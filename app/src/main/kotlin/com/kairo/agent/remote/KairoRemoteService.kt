package com.kairo.agent.remote

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.kairo.agent.MainActivity
import com.kairo.agent.R
import com.kairo.agent.data.AgentSettingsStore
import com.kairo.agent.data.isUsableRemoteControlCredential

/**
 * Foreground service hosting [KairoRemoteServer] on the local Wi-Fi network.
 */
class KairoRemoteService : Service() {

    private var server: KairoRemoteServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val settings = AgentSettingsStore(this).ensureRemoteControlCredential()
        if (!isUsableRemoteControlCredential(settings.remoteControlPin)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val port = settings.remoteControlPort
        val url = KairoRemoteServer.buildLocalUrl(port)
        val notification = buildNotification(url)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        if (server == null) {
            server = KairoRemoteServer(applicationContext, port).also { it.start() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        server?.stop()
        server = null
        super.onDestroy()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Kairo Web Remote Control",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    private fun buildNotification(url: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, KairoRemoteService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Kairo Remote Control Active")
            .setContentText("Open $url on your browser")
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "kairo_remote_control"
        private const val NOTIFICATION_ID = 4042
        private const val ACTION_STOP = "com.kairo.agent.remote.STOP"

        fun syncWithSettings(context: Context, enabled: Boolean) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, KairoRemoteService::class.java)
            if (enabled) {
                val settings = AgentSettingsStore(appCtx).ensureRemoteControlCredential()
                if (!isUsableRemoteControlCredential(settings.remoteControlPin)) return
                appCtx.startForegroundService(intent)
            } else {
                appCtx.stopService(intent)
            }
        }
    }
}
