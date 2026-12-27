package com.kairo.agent

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.lifecycleScope
import com.kairo.agent.agent.AgentPersona
import com.kairo.agent.agent.AgentRunner
import com.kairo.agent.agent.AgentStreamEvent
import com.kairo.agent.agent.AndroidAgentTools
import com.kairo.agent.agent.NerdStats
import com.kairo.agent.agent.ScreenContextHolder
import com.kairo.agent.agent.ToolConfirmationKind
import com.kairo.agent.data.AgentSettingsStore
import com.kairo.agent.data.ChatHistoryStore
import com.kairo.agent.engine.GemmaAssistantEngine
import com.kairo.agent.engine.ModelAvailability
import com.kairo.agent.ui.components.ToolConfirmationDialog
import com.kairo.agent.ui.components.isExternalWarningSuppressed
import com.kairo.agent.ui.components.toolConfirmationWarningKey
import com.kairo.agent.ui.main.PendingToolConfirmation
import com.kairo.agent.ui.overlay.GemmaAssistantSheet
import com.kairo.agent.ui.theme.GemmATheme
import com.kairo.agent.voice.VoiceController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Translucent floating agent overlay triggered by ACTION_ASSIST or LaunchOverlayActivity.
 */
class AssistantOverlayActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.kairo.agent.data.LocaleHelper.wrapContext(newBase))
    }

    private val engine by lazy { GemmaAssistantEngine() }
    private val agentTools by lazy { AndroidAgentTools(this) }
    private val agentRunner by lazy { AgentRunner(engine, agentTools) }
    private val chatHistory by lazy { ChatHistoryStore(this) }
    private val settingsStore by lazy { AgentSettingsStore(this) }
    private lateinit var voiceController: VoiceController

    private val conversationHistory = mutableListOf<Pair<String, String>>()
    private var lastPrompt by mutableStateOf<String?>(null)
    private var responseText by mutableStateOf("")
    private var isGenerating by mutableStateOf(false)
    private var statusMessage by mutableStateOf<String?>(null)
    private var actionSummary by mutableStateOf<String?>(null)
    private var actionSuccess by mutableStateOf(true)
    private var attachedImage by mutableStateOf<Bitmap?>(null)
    private var isScreenAttachment by mutableStateOf(false)
    private var selectedPersona by mutableStateOf(AgentPersona.DEFAULT)
    private var nerdStats by mutableStateOf<NerdStats?>(null)
    private var miniMode by mutableStateOf(false)
    private var pendingToolConfirmation by mutableStateOf<PendingToolConfirmation?>(null)
    private var activeGenerationJob: Job? = null

    private val requestAudioPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) voiceController.toggleListening()
        else statusMessage = getString(R.string.overlay_mic_needed)
    }

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val bitmap = ScreenContextHolder.decodeBitmapFromUri(this, uri)
            if (bitmap != null) {
                attachedImage = bitmap
                capturedScreenText = null
                isScreenAttachment = false
                statusMessage = null
            } else {
                statusMessage = getString(R.string.overlay_image_load_error)
            }
        }
    }

    private var activeAssistSessionId by mutableStateOf<String?>(null)
    private var capturedScreenText by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply {
                blurBehindRadius = 52
            }
        }
        val settings = settingsStore.load()
        miniMode = settings.miniModeOverlay
        voiceController = VoiceController(this) { spokenPrompt ->
            submitPrompt(spokenPrompt)
        }
        applyInitialExtras(intent)

        lifecycleScope.launch {
            if (!settings.bypassCompatibility) {
                when (engine.queryAvailability(settings.aiCoreModelProfile)) {
                    ModelAvailability.AVAILABLE -> {
                        statusMessage = null
                        engine.warmupModel(settings.aiCoreModelProfile)
                    }
                    ModelAvailability.DOWNLOADABLE -> {
                        statusMessage = getString(R.string.overlay_model_downloadable)
                    }
                    ModelAvailability.DOWNLOADING -> {
                        statusMessage = getString(R.string.overlay_model_downloading)
                    }
                    ModelAvailability.UNAVAILABLE, ModelAvailability.CHECKING -> {
                        statusMessage = getString(R.string.overlay_model_unavailable)
                    }
                }
            }
        }

        setContent {
            val voiceState by voiceController.state.collectAsState()
            val hasScreenText = !capturedScreenText.isNullOrBlank() ||
                activeAssistSessionId?.let { ScreenContextHolder.snapshot(it)?.hasContent == true } == true

            var showNerdStats by remember { mutableStateOf(settingsStore.load().showNerdStats) }
            var typingHapticsEnabled by remember { mutableStateOf(settingsStore.load().typingHapticsEnabled) }
            LifecycleResumeEffect(Unit) {
                val latest = settingsStore.load()
                showNerdStats = latest.showNerdStats
                typingHapticsEnabled = latest.typingHapticsEnabled
                onPauseOrDispose {}
            }

            GemmATheme(darkTheme = true) {
                GemmaAssistantSheet(
                    responseText = responseText,
                    isGenerating = isGenerating,
                    isListening = voiceState.isListening,
                    rmsDb = voiceState.rmsDb,
                    partialTranscript = voiceState.partialText,
                    ttsEnabled = voiceState.ttsEnabled,
                    statusMessage = voiceState.voiceError ?: statusMessage,
                    actionSummary = actionSummary,
                    actionSuccess = actionSuccess,
                    attachedImage = attachedImage,
                    isScreenAttachment = isScreenAttachment,
                    hasScreenContext = hasScreenText,
                    selectedPersona = selectedPersona,
                    nerdStats = nerdStats,
                    showNerdStats = showNerdStats,
                    typingHapticsEnabled = typingHapticsEnabled,
                    miniMode = miniMode,
                    onSelectPersona = { selectedPersona = it },
                    onToggleMiniMode = { miniMode = !miniMode },
                    onThinkHarder = {
                        lastPrompt?.let { submitPrompt(it, thinkHarder = true) }
                    },
                    onStopGeneration = ::stopGeneration,
                    onSend = { submitPrompt(it, thinkHarder = false) },
                    onMicClick = ::handleMicClick,
                    onPickImage = {
                        pickImageLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onAttachScreen = ::attachCapturedScreen,
                    onClearAttachment = {
                        attachedImage = null
                        isScreenAttachment = false
                    },
                    onToggleTts = { voiceController.setTtsEnabled(!voiceState.ttsEnabled) },
                    onOpenFullscreen = {
                        val turnsToHandoff = buildList {
                            conversationHistory.forEach { (p, r) ->
                                add(com.kairo.agent.data.OverlayHandoffTurn(prompt = p, response = r))
                            }
                            val pendingPrompt = lastPrompt
                            if (!pendingPrompt.isNullOrBlank() && conversationHistory.lastOrNull()?.first != pendingPrompt) {
                                add(
                                    com.kairo.agent.data.OverlayHandoffTurn(
                                        prompt = pendingPrompt,
                                        response = responseText,
                                        actionSummary = actionSummary,
                                        image = attachedImage
                                    )
                                )
                            }
                        }
                        com.kairo.agent.data.OverlayHandoffHolder.setTurns(turnsToHandoff)
                        activeAssistSessionId?.let(ScreenContextHolder::discardSession)
                        activeAssistSessionId = null
                        runCatching {
                            val launch = packageManager.getLaunchIntentForPackage(packageName)
                                ?: Intent(this, MainActivity::class.java)
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            startActivity(launch)
                        }
                        finish()
                    },
                    onDismiss = {
                        activeAssistSessionId?.let(ScreenContextHolder::discardSession)
                        activeAssistSessionId = null
                        finish()
                    }
                )

                pendingToolConfirmation?.let { pending ->
                    ToolConfirmationDialog(
                        toolName = pending.toolName,
                        detail = pending.detail,
                        kind = pending.kind,
                        onDecision = pending.onDecision
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyInitialExtras(intent)
    }

    private fun applyInitialExtras(intent: Intent?) {
        val initialResponse = intent?.getStringExtra(EXTRA_INITIAL_RESPONSE)
        val initialAction = intent?.getStringExtra(EXTRA_ACTION_SUMMARY)
        if (!initialResponse.isNullOrBlank()) {
            responseText = initialResponse
            actionSummary = initialAction
            actionSuccess = true
            statusMessage = null
        }
        val newAssistSessionId = intent?.getStringExtra(EXTRA_ASSIST_SESSION_ID)?.takeIf { it.isNotBlank() }
        if (newAssistSessionId != null && newAssistSessionId != activeAssistSessionId) {
            activeAssistSessionId?.let(ScreenContextHolder::discardSession)
            activeAssistSessionId = newAssistSessionId
            attachCapturedScreen(newAssistSessionId)
        }
        if (intent?.getBooleanExtra(EXTRA_AUTO_LISTEN, false) == true ||
            intent?.getBooleanExtra("start_voice", false) == true
        ) {
            miniMode = false
            handleMicClick()
        }
    }

    private fun attachCapturedScreen(sessionId: String? = activeAssistSessionId) {
        val id = sessionId ?: return
        val snap = ScreenContextHolder.snapshot(id) ?: return
        if (snap.hasContent) {
            attachedImage = snap.screenshot
            capturedScreenText = snap.screenText
            isScreenAttachment = true
        }
    }

    private fun handleMicClick() {
        if ("mic" in AgentSettingsStore(this).load().disabledConnections) {
            Toast.makeText(this, getString(R.string.conn_mic_disabled_msg), Toast.LENGTH_SHORT).show()
            return
        }
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) voiceController.toggleListening()
        else requestAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        isGenerating = false
        pendingToolConfirmation = null
        actionSummary = getString(R.string.generation_stopped_status)
        actionSuccess = false
    }

    private fun submitPrompt(prompt: String, thinkHarder: Boolean = false) {
        activeGenerationJob?.cancel()
        lastPrompt = prompt
        responseText = ""
        statusMessage = null
        actionSummary = null
        actionSuccess = true
        isGenerating = true
        voiceController.stopSpeaking()

        val imageToSend = attachedImage
        val consumed = if (isScreenAttachment) activeAssistSessionId?.let(ScreenContextHolder::consumeSession) else null
        val screenText = if (isScreenAttachment) (consumed?.screenText ?: capturedScreenText) else null
        attachedImage = null
        capturedScreenText = null
        isScreenAttachment = false
        val currentSettings = settingsStore.load()

        activeGenerationJob = lifecycleScope.launch {
            agentRunner.run(
                userPrompt = prompt,
                image = imageToSend,
                screenText = screenText,
                conversationHistory = conversationHistory.toList(),
                persona = selectedPersona,
                thinkHarder = thinkHarder,
                settings = currentSettings,
                confirmToolAction = { toolName, detail, kind ->
                    val warnKey = toolConfirmationWarningKey(kind)
                    if (warnKey != null && isExternalWarningSuppressed(this@AssistantOverlayActivity, warnKey)) {
                        true
                    } else {
                        val deferred = CompletableDeferred<Boolean>()
                        pendingToolConfirmation = PendingToolConfirmation(
                            toolName = toolName,
                            detail = detail,
                            kind = kind,
                            onDecision = { allowed ->
                                pendingToolConfirmation = null
                                deferred.complete(allowed)
                            }
                        )
                        deferred.await()
                    }
                }
            )
                .catch { error ->
                    statusMessage = error.localizedMessage ?: "Failed to generate response."
                    isGenerating = false
                }
                .collect { event ->
                    when (event) {
                        is AgentStreamEvent.PartialText -> {
                            responseText = event.text
                            nerdStats = event.stats
                        }
                        is AgentStreamEvent.RunningTool -> {
                            actionSummary = "Running ${event.toolName.replace('_', ' ')}..."
                            actionSuccess = true
                        }
                        is AgentStreamEvent.ToolCompleted -> {
                            actionSummary = event.summary
                            actionSuccess = event.success
                        }
                        is AgentStreamEvent.Finished -> {
                            isGenerating = false
                            responseText = event.finalText
                            nerdStats = event.stats
                            conversationHistory.add(prompt to event.finalText)
                            if (event.actionSummary != null) {
                                actionSummary = event.actionSummary
                                actionSuccess = event.actionSuccess
                            }
                            chatHistory.saveChat(
                                prompt = prompt,
                                response = event.finalText,
                                actionSummary = event.actionSummary
                            )
                            if (event.finalText.isNotEmpty()) {
                                voiceController.speakIfEnabled(event.finalText)
                            }
                        }
                    }
                }
        }
    }

    override fun onDestroy() {
        runCatching { activeGenerationJob?.cancel() }
        activeAssistSessionId?.let(ScreenContextHolder::discardSession)
        activeAssistSessionId = null
        runCatching { voiceController.release() }
        runCatching { engine.shutdown() }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_INITIAL_RESPONSE = "extra_initial_response"
        const val EXTRA_ACTION_SUMMARY = "extra_action_summary"
        const val EXTRA_AUTO_LISTEN = "extra_auto_listen"
        const val EXTRA_ASSIST_SESSION_ID = "extra_assist_session_id"
    }
}
