package com.kairo.agent

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kairo.agent.agent.ScreenContextHolder
import com.kairo.agent.data.AgentSettingsStore
import com.kairo.agent.ui.components.ToolConfirmationDialog
import com.kairo.agent.ui.components.isExternalWarningSuppressed
import com.kairo.agent.ui.components.toolConfirmationWarningKey
import com.kairo.agent.ui.overlay.AssistantOverlayViewModel
import com.kairo.agent.ui.overlay.GemmaAssistantSheet
import com.kairo.agent.ui.theme.GemmATheme
import com.kairo.agent.voice.VoiceController
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.FoldingFeature

/**
 * Translucent floating agent overlay triggered by ACTION_ASSIST or LaunchOverlayActivity.
 */
class AssistantOverlayActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.kairo.agent.data.LocaleHelper.wrapContext(newBase))
    }

    private val viewModel: AssistantOverlayViewModel by viewModels()
    private val settingsStore by lazy { AgentSettingsStore(this) }
    private lateinit var voiceController: VoiceController

    private val requestAudioPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) voiceController.toggleListening()
        else viewModel.updateStatusMessage(getString(R.string.overlay_mic_needed))
    }

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val bitmap = ScreenContextHolder.decodeBitmapFromUri(this, uri)
            viewModel.attachImage(bitmap)
        }
    }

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

        voiceController = VoiceController(this) { spokenPrompt ->
            viewModel.submitPrompt(
                prompt = spokenPrompt,
                thinkHarder = false,
                onSpeakRequest = { voiceController.speakIfEnabled(it) },
                onStopSpeakingRequest = { voiceController.stopSpeaking() },
                isExternalWarningSuppressedCheck = { isExternalWarningSuppressed(this, it) }
            )
        }

        applyInitialExtras(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            val voiceState by voiceController.state.collectAsState()
            val hasScreenContext = uiState.attachedImage != null ||
                !uiState.attachedScreenText.isNullOrBlank()

            val windowLayoutFlow = remember(this) {
                WindowInfoTracker.getOrCreate(this).windowLayoutInfo(this)
            }
            val windowLayoutInfo by windowLayoutFlow.collectAsState(initial = null)
            var showNerdStats by remember { mutableStateOf(settingsStore.load().showNerdStats) }
            var typingHapticsEnabled by remember { mutableStateOf(settingsStore.load().typingHapticsEnabled) }
            LifecycleResumeEffect(Unit) {
                val latest = settingsStore.load()
                showNerdStats = latest.showNerdStats
                typingHapticsEnabled = latest.typingHapticsEnabled
                onPauseOrDispose {}
            }
            
            val foldingFeature = windowLayoutInfo?.displayFeatures?.filterIsInstance<FoldingFeature>()?.firstOrNull()
            val isTabletop = foldingFeature?.state == FoldingFeature.State.HALF_OPENED && 
                             foldingFeature.orientation == FoldingFeature.Orientation.HORIZONTAL

            GemmATheme(darkTheme = true) {
                GemmaAssistantSheet(
                    responseText = uiState.responseText,
                    isGenerating = uiState.isGenerating,
                    isListening = voiceState.isListening,
                    rmsDb = voiceState.rmsDb,
                    partialTranscript = voiceState.partialText,
                    ttsEnabled = voiceState.ttsEnabled,
                    statusMessage = voiceState.voiceError ?: uiState.statusMessage,
                    actionSummary = uiState.actionSummary,
                    actionSuccess = uiState.actionSuccess,
                    attachedImage = uiState.attachedImage,
                    isScreenAttachment = uiState.isScreenAttachment,
                    hasScreenContext = hasScreenContext,
                    selectedPersona = uiState.selectedPersona,
                    nerdStats = uiState.nerdStats,
                    showNerdStats = showNerdStats,
                    typingHapticsEnabled = typingHapticsEnabled,
                    miniMode = uiState.miniMode,
                    isTabletop = isTabletop,
                    onSelectPersona = { viewModel.selectPersona(it) },
                    onToggleMiniMode = { viewModel.toggleMiniMode() },
                    onThinkHarder = {
                        uiState.lastPrompt?.let {
                            viewModel.submitPrompt(
                                prompt = it,
                                thinkHarder = true,
                                onSpeakRequest = { text -> voiceController.speakIfEnabled(text) },
                                onStopSpeakingRequest = { voiceController.stopSpeaking() },
                                isExternalWarningSuppressedCheck = { warnKey -> isExternalWarningSuppressed(this@AssistantOverlayActivity, warnKey) }
                            )
                        }
                    },
                    onStopGeneration = { viewModel.stopGeneration() },
                    onSend = {
                        viewModel.submitPrompt(
                            prompt = it,
                            thinkHarder = false,
                            onSpeakRequest = { text -> voiceController.speakIfEnabled(text) },
                            onStopSpeakingRequest = { voiceController.stopSpeaking() },
                            isExternalWarningSuppressedCheck = { warnKey -> isExternalWarningSuppressed(this@AssistantOverlayActivity, warnKey) }
                        )
                    },
                    onMicClick = ::handleMicClick,
                    onPickImage = {
                        pickImageLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onAttachScreen = { viewModel.attachCapturedScreen() },
                    onClearAttachment = { viewModel.clearAttachment() },
                    onToggleTts = { voiceController.setTtsEnabled(!voiceState.ttsEnabled) },
                    onOpenFullscreen = {
                        val turnsToHandoff = buildList {
                            uiState.conversationHistory.forEach { (p, r) ->
                                add(com.kairo.agent.data.OverlayHandoffTurn(prompt = p, response = r))
                            }
                            val pendingPrompt = uiState.lastPrompt
                            if (!pendingPrompt.isNullOrBlank() && uiState.conversationHistory.lastOrNull()?.first != pendingPrompt) {
                                add(
                                    com.kairo.agent.data.OverlayHandoffTurn(
                                        prompt = pendingPrompt,
                                        response = uiState.responseText,
                                        actionSummary = uiState.actionSummary,
                                        image = uiState.attachedImage
                                    )
                                )
                            }
                        }
                        com.kairo.agent.data.OverlayHandoffHolder.setTurns(turnsToHandoff)
                        viewModel.discardAssistContext()
                        runCatching {
                            val launch = packageManager.getLaunchIntentForPackage(packageName)
                                ?: Intent(this, MainActivity::class.java)
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            startActivity(launch)
                        }
                        finish()
                    },
                    onDismiss = {
                        viewModel.discardAssistContext()
                        finish()
                    }
                )

                uiState.pendingToolConfirmation?.let { pending ->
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
        viewModel.applyInitialExtras(
            initialResponse = intent?.getStringExtra(EXTRA_INITIAL_RESPONSE),
            initialAction = intent?.getStringExtra(EXTRA_ACTION_SUMMARY),
            assistSessionId = intent?.getStringExtra(EXTRA_ASSIST_SESSION_ID),
            autoListen = intent?.getBooleanExtra(EXTRA_AUTO_LISTEN, false) == true ||
                intent?.getBooleanExtra("start_voice", false) == true
        )

        if (intent?.getBooleanExtra(EXTRA_AUTO_LISTEN, false) == true ||
            intent?.getBooleanExtra("start_voice", false) == true
        ) {
            handleMicClick()
        }
    }

    private fun handleMicClick() {
        if ("mic" in settingsStore.load().disabledConnections) {
            Toast.makeText(this, getString(R.string.conn_mic_disabled_msg), Toast.LENGTH_SHORT).show()
            return
        }
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) voiceController.toggleListening()
        else requestAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    override fun onDestroy() {
        viewModel.discardAssistContext()
        runCatching { voiceController.release() }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_INITIAL_RESPONSE = "extra_initial_response"
        const val EXTRA_ACTION_SUMMARY = "extra_action_summary"
        const val EXTRA_AUTO_LISTEN = "extra_auto_listen"
        const val EXTRA_ASSIST_SESSION_ID = "extra_assist_session_id"
    }
}
