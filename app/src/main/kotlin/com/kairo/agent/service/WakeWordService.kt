package com.kairo.agent.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.kairo.agent.AssistantOverlayActivity
import com.kairo.agent.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Optional foreground service that listens for "Hey GemmA" / "GemmA" and launches the overlay.
 */
class WakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var shouldListen = false
    private var lastTriggerMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!hasMicrophonePermission()) {
            stopSelf()
            return
        }
        createNotificationChannel()
        val fgsStarted = runCatching {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), fgsType)
            true
        }.getOrDefault(false)
        if (!fgsStarted) {
            stopSelf()
            return
        }
        _isRunning.value = true
        shouldListen = true
        mainHandler.post { startListeningCycle() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !hasMicrophonePermission()) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun createRecognizer(): SpeechRecognizer? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        ) {
            runCatching { return SpeechRecognizer.createOnDeviceSpeechRecognizer(this) }
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return null
        return runCatching { SpeechRecognizer.createSpeechRecognizer(this) }.getOrNull()
    }

    private fun resetRecognizer() {
        runCatching { speechRecognizer?.cancel() }
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    private fun startListeningCycle() {
        if (!shouldListen) return

        if (speechRecognizer == null) {
            speechRecognizer = createRecognizer()?.apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit

                    override fun onError(error: Int) {
                        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                            shouldListen = false
                            stopSelf()
                            return
                        }
                        val isBusyOrClient = error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                            error == SpeechRecognizer.ERROR_CLIENT
                        if (isBusyOrClient) {
                            resetRecognizer()
                        }
                        scheduleRestart(delayMs = if (isBusyOrClient) 900L else 250L)
                    }

                    override fun onResults(results: Bundle?) {
                        val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        val triggered = checkWakeCandidates(candidates)
                        if (!triggered) {
                            scheduleRestart(delayMs = 200L)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val candidates = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            .orEmpty()
                        checkWakeCandidates(candidates)
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }
        }
        if (speechRecognizer == null) {
            scheduleRestart(delayMs = 1500L)
            return
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
        }
        runCatching { speechRecognizer?.startListening(intent) }
            .onFailure {
                resetRecognizer()
                scheduleRestart(delayMs = 1000L)
            }
    }

    private fun checkWakeCandidates(candidates: List<String>): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastTriggerMs <= COOLDOWN_MS) return false
        val triggered = candidates.any { matchesWakePhrase(it) }
        if (!triggered) return false

        lastTriggerMs = now
        // Release SpeechRecognizer before launching overlay so AssistantOverlayActivity can grab the mic cleanly.
        resetRecognizer()
        val overlayIntent = Intent(this, AssistantOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(AssistantOverlayActivity.EXTRA_AUTO_LISTEN, true)
        }
        runCatching { startActivity(overlayIntent) }
        scheduleRestart(delayMs = POST_TRIGGER_RESUME_MS)
        return true
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!shouldListen) return
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({ startListeningCycle() }, delayMs)
    }

    override fun onDestroy() {
        shouldListen = false
        mainHandler.removeCallbacksAndMessages(null)
        resetRecognizer()
        _isRunning.value = false
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Kairo Wake Word",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Listens for \"Hey Kairo\" in the background"
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WakeWordService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Kairo Wake Word Active")
            .setContentText("Say \"Hey Kairo\" to open the agent overlay")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "gemma_wake_word"
        private const val NOTIFICATION_ID = 4201
        private const val ACTION_STOP = "com.kairo.agent.action.STOP_WAKE_WORD"
        private const val COOLDOWN_MS = 3500L
        private const val POST_TRIGGER_RESUME_MS = 6000L
        // Recognizes "Kairo" (/kaj/roo/) and common EN/NL speech-to-text phonetic matches
        private val WAKE_PHRASES = listOf(
            "hey kairo", "ok kairo", "hi kairo", "kairo",
            "hey cairo", "ok cairo", "cairo",
            "hey kyro", "ok kyro", "kyro",
            "hey kayro", "kayro", "keiro", "kero", "kiro", "heiro",
            "kai roo", "ky roo", "kai ro", "kai row", "kairoo", "kaiju", "karo",
            "hey carol", "hey kilo", "hey gyro"
        )

        internal fun matchesWakePhrase(rawTranscript: String): Boolean {
            val normalized = rawTranscript.lowercase(Locale.ROOT).trim()
            if (normalized.isEmpty()) return false
            return WAKE_PHRASES.any { normalized.contains(it) }
        }

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, WakeWordService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeWordService::class.java))
        }
    }
}
