package com.kairo.agent.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kairo.agent.MainActivity
import com.kairo.agent.R
import com.kairo.agent.data.PluginManager

/**
 * Posts a single deduplicated local notification when opted-in background plugin checks
 * discover updates, provided notification permission is already granted.
 */
object PluginUpdateNotifier {
    private const val CHANNEL_ID = "kairo_plugin_updates"
    private const val NOTIFICATION_ID = 4209
    private const val KEY_LAST_NOTIFIED_SIG = "last_notified_plugin_updates"

    fun notifyIfPermitted(context: Context, updates: List<PluginUpdateInfo>) {
        if (updates.isEmpty()) return
        val appContext = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val signature = updates
            .sortedBy { it.packageName }
            .joinToString("|") { "${it.packageName}:${it.latestVersion}" }
        val prefs = appContext.getSharedPreferences(PluginManager.PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_LAST_NOTIFIED_SIG, null) == signature) {
            return
        }

        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            appContext.getString(R.string.plugin_update_notif_channel),
            NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannel(channel)

        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_SETTINGS_CATEGORY, "PLUGINS")
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (updates.size == 1) {
            appContext.getString(R.string.plugin_update_notif_single_title, updates.first().pluginName)
        } else {
            appContext.getString(R.string.plugin_update_notif_multi_title, updates.size)
        }
        val text = if (updates.size == 1) {
            val u = updates.first()
            appContext.getString(R.string.plugin_update_notif_single_body, u.currentVersion, u.latestVersion)
        } else {
            updates.joinToString(", ") { "${it.pluginName} v${it.latestVersion}" }
        }

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.oneui_tw_ic_ai_assistant)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            manager.notify(NOTIFICATION_ID, notification)
            prefs.edit().putString(KEY_LAST_NOTIFIED_SIG, signature).apply()
        }
    }
}
