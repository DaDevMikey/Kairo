package com.kairo.agent.ui.overlay

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import com.kairo.agent.ui.main.PendingToolConfirmation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AssistantOverlayUiState(
    val conversationHistory: List<Pair<String, String>> = emptyList(),
    val lastPrompt: String? = null,
    val responseText: String = "",
    val isGenerating: Boolean = false,
    val statusMessage: String? = null,
    val actionSummary: String? = null,
    val actionSuccess: Boolean = true,
    val attachedImage: Bitmap? = null,
    val attachedScreenText: String? = null,
    val isScreenAttachment: Boolean = false,
    val selectedPersona: AgentPersona = AgentPersona.DEFAULT,
    val nerdStats: NerdStats? = null,
    val miniMode: Boolean = false,
    val pendingToolConfirmation: PendingToolConfirmation? = null
)

class AssistantOverlayViewModel(application: Application) : AndroidViewModel(application) {

    private val engine = GemmaAssistantEngine()
    private val agentTools = AndroidAgentTools(application)
    private val agentRunner = AgentRunner(engine, agentTools)
    private val chatHistory = ChatHistoryStore(application)
    private val settingsStore = AgentSettingsStore(application)

    private val _uiState = MutableStateFlow(AssistantOverlayUiState())
    val uiState: StateFlow<AssistantOverlayUiState> = _uiState.asStateFlow()

    private var activeGenerationJob: Job? = null
    private var activeAssistSessionId: String? = null

    init {
        val settings = settingsStore.load()
        _uiState.update { it.copy(miniMode = settings.miniModeOverlay) }

        viewModelScope.launch {
            if (!settings.bypassCompatibility) {
                when (engine.queryAvailability(settings.aiCoreModelProfile)) {
                    ModelAvailability.AVAILABLE -> {
                        _uiState.update { it.copy(statusMessage = null) }
                        engine.warmupModel(settings.aiCoreModelProfile)
                    }
                    ModelAvailability.DOWNLOADABLE -> {
                        _uiState.update { it.copy(statusMessage = "AI Core model needs to be downloaded.") }
                    }
                    ModelAvailability.DOWNLOADING -> {
                        _uiState.update { it.copy(statusMessage = "AI Core model is currently downloading.") }
                    }
                    ModelAvailability.UNAVAILABLE, ModelAvailability.CHECKING -> {
                        _uiState.update { it.copy(statusMessage = "AI Core model is unavailable.") }
                    }
                }
            }
        }
    }

    fun applyInitialExtras(
        initialResponse: String?,
        initialAction: String?,
        assistSessionId: String?,
        autoListen: Boolean
    ) {
        _uiState.update { state ->
            var newState = state
            if (!initialResponse.isNullOrBlank()) {
                newState = newState.copy(
                    responseText = initialResponse,
                    actionSummary = initialAction,
                    actionSuccess = true,
                    statusMessage = null
                )
            }
            if (autoListen) {
                newState = newState.copy(miniMode = false)
            }
            newState
        }

        if (assistSessionId != null) {
            activeAssistSessionId
                ?.takeIf { it != assistSessionId }
                ?.let(ScreenContextHolder::discardSession)
            activeAssistSessionId = assistSessionId
            attachCapturedScreen()
        } else {
            discardAssistContext()
        }
    }

    fun attachCapturedScreen() {
        val sessionId = activeAssistSessionId ?: return
        val context = ScreenContextHolder.snapshot(sessionId)
        _uiState.update {
            it.copy(
                attachedImage = context?.screenshot,
                attachedScreenText = context?.screenText,
                isScreenAttachment = context?.hasContent == true
            )
        }
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _uiState.update {
            it.copy(
                isGenerating = false,
                pendingToolConfirmation = null,
                actionSummary = "Generation stopped.",
                actionSuccess = false
            )
        }
    }

    fun submitPrompt(
        prompt: String,
        thinkHarder: Boolean = false,
        onSpeakRequest: (String) -> Unit = {},
        onStopSpeakingRequest: () -> Unit = {},
        isExternalWarningSuppressedCheck: (String) -> Boolean
    ) {
        activeGenerationJob?.cancel()
        onStopSpeakingRequest()

        _uiState.update { state ->
            state.copy(
                lastPrompt = prompt,
                responseText = "",
                statusMessage = null,
                actionSummary = null,
                actionSuccess = true,
                isGenerating = true
            )
        }

        val currentState = _uiState.value
        val imageToSend = currentState.attachedImage
        val screenText = currentState.attachedScreenText.takeIf { currentState.isScreenAttachment }

        activeAssistSessionId?.let(ScreenContextHolder::consumeSession)
        activeAssistSessionId = null

        _uiState.update {
            it.copy(
                attachedImage = null,
                attachedScreenText = null,
                isScreenAttachment = false
            )
        }

        val currentSettings = settingsStore.load()

        activeGenerationJob = viewModelScope.launch {
            agentRunner.run(
                userPrompt = prompt,
                image = imageToSend,
                screenText = screenText,
                conversationHistory = _uiState.value.conversationHistory.toList(),
                persona = _uiState.value.selectedPersona,
                thinkHarder = thinkHarder,
                settings = currentSettings,
                confirmToolAction = { toolName, detail, kind ->
                    val warnKey = com.kairo.agent.ui.components.toolConfirmationWarningKey(kind)
                    if (warnKey != null && isExternalWarningSuppressedCheck(warnKey)) {
                        true
                    } else {
                        val deferred = CompletableDeferred<Boolean>()
                        _uiState.update { state ->
                            state.copy(
                                pendingToolConfirmation = PendingToolConfirmation(
                                    toolName = toolName,
                                    detail = detail,
                                    kind = kind,
                                    onDecision = { allowed ->
                                        _uiState.update { it.copy(pendingToolConfirmation = null) }
                                        deferred.complete(allowed)
                                    }
                                )
                            )
                        }
                        deferred.await()
                    }
                }
            )
            .catch { error ->
                _uiState.update {
                    it.copy(
                        statusMessage = error.localizedMessage ?: "Failed to generate response.",
                        isGenerating = false
                    )
                }
            }
            .collect { event ->
                when (event) {
                    is AgentStreamEvent.PartialText -> {
                        _uiState.update { it.copy(responseText = event.text, nerdStats = event.stats) }
                    }
                    is AgentStreamEvent.RunningTool -> {
                        _uiState.update {
                            it.copy(
                                actionSummary = "Running ${event.toolName.replace('_', ' ')}...",
                                actionSuccess = true
                            )
                        }
                    }
                    is AgentStreamEvent.ToolCompleted -> {
                        _uiState.update {
                            it.copy(
                                actionSummary = event.summary,
                                actionSuccess = event.success
                            )
                        }
                    }
                    is AgentStreamEvent.Finished -> {
                        val finalHistory = _uiState.value.conversationHistory.toMutableList()
                        finalHistory.add(prompt to event.finalText)

                        _uiState.update { state ->
                            var newState = state.copy(
                                isGenerating = false,
                                responseText = event.finalText,
                                nerdStats = event.stats,
                                conversationHistory = finalHistory
                            )
                            if (event.actionSummary != null) {
                                newState = newState.copy(
                                    actionSummary = event.actionSummary,
                                    actionSuccess = event.actionSuccess
                                )
                            }
                            newState
                        }

                        chatHistory.saveChat(
                            prompt = prompt,
                            response = event.finalText,
                            actionSummary = event.actionSummary
                        )
                        if (event.finalText.isNotEmpty()) {
                            onSpeakRequest(event.finalText)
                        }
                    }
                }
            }
        }
    }

    fun selectPersona(persona: AgentPersona) {
        _uiState.update { it.copy(selectedPersona = persona) }
    }

    fun toggleMiniMode() {
        _uiState.update { it.copy(miniMode = !it.miniMode) }
    }

    fun attachImage(bitmap: Bitmap?) {
        if (bitmap != null) {
            _uiState.update {
                it.copy(
                    attachedImage = bitmap,
                    attachedScreenText = null,
                    isScreenAttachment = false,
                    statusMessage = null
                )
            }
        } else {
            _uiState.update { it.copy(statusMessage = "Failed to load image.") }
        }
    }

    fun clearAttachment() {
        _uiState.update {
            it.copy(
                attachedImage = null,
                attachedScreenText = null,
                isScreenAttachment = false
            )
        }
    }

    fun discardAssistContext() {
        val sessionId = activeAssistSessionId ?: return
        ScreenContextHolder.discardSession(sessionId)
        activeAssistSessionId = null
        _uiState.update {
            if (it.isScreenAttachment) {
                it.copy(
                    attachedImage = null,
                    attachedScreenText = null,
                    isScreenAttachment = false
                )
            } else {
                it.copy(attachedScreenText = null)
            }
        }
    }

    fun updateStatusMessage(message: String?) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    override fun onCleared() {
        activeGenerationJob?.cancel()
        discardAssistContext()
        runCatching { engine.shutdown() }
        super.onCleared()
    }
}
