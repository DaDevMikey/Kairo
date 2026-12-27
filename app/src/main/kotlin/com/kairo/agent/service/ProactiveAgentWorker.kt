package com.kairo.agent.service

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
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kairo.agent.MainActivity
import com.kairo.agent.R
import com.kairo.agent.agent.AgentPersona
import com.kairo.agent.agent.AgentRunner
import com.kairo.agent.agent.AgentStreamEvent
import com.kairo.agent.agent.AndroidAgentTools
import com.kairo.agent.data.AgentSettingsStore
import com.kairo.agent.data.EngineBackendMode
import com.kairo.agent.engine.GemmaAssistantEngine
import com.kairo.agent.engine.ModelAvailability
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.lastOrNull
import java.util.concurrent.TimeUnit

class ProactiveAgentWorker(
    private val appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = AgentSettingsStore(appContext).load()

        // Skip if background proactive mode is disabled in settings or if AI model is unavailable
        val engine = GemmaAssistantEngine()
        if (settings.backendMode == EngineBackendMode.AICORE &&
            !settings.bypassCompatibility &&
            engine.queryAvailability(settings.aiCoreModelProfile) != ModelAvailability.AVAILABLE
        ) {
            engine.shutdown()
            return Result.success()
        }

        val tools = AndroidAgentTools(appContext)
        val runner = AgentRunner(engine, tools)

        val prompt = "Provide a brief 2-sentence proactive morning summary based on device status and recent notifications."

        try {
            val event = runner.run(
                userPrompt = prompt,
                persona = AgentPersona.TLDR,
                settings = settings,
                unattendedToolAllowlist = PROACTIVE_READ_ONLY_TOOLS
            ).lastOrNull()

            if (event is AgentStreamEvent.Finished && event.finalText.isNotBlank()) {
                sendProactiveNotification(event.finalText)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Silently ignore background failures
        } finally {
            engine.shutdown()
        }

        return Result.success()
    }

    private fun sendProactiveNotification(summaryText: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val channelId = "kairo_proactive_channel"
        val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Kairo Proactive Insights",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily proactive background summaries and device insights from Kairo"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Kairo Daily Brief")
            .setContentText(summaryText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summaryText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching { notificationManager.notify(PROACTIVE_NOTIFICATION_ID, notification) }
    }

    companion object {
        private const val WORK_NAME = "kairo_proactive_brief_work"
        private const val PROACTIVE_NOTIFICATION_ID = 8842
        private val PROACTIVE_READ_ONLY_TOOLS = setOf("get_device_status", "get_notifications")

        fun schedule(context: Context) {
            val workRequest = PeriodicWorkRequestBuilder<ProactiveAgentWorker>(12, TimeUnit.HOURS)
                .setInitialDelay(1, TimeUnit.HOURS)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                workRequest
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
