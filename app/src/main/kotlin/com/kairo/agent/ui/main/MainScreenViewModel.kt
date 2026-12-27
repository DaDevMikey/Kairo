package com.kairo.agent.ui.main

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.genai.common.DownloadStatus
import com.kairo.agent.agent.AgentPersona
import com.kairo.agent.agent.AgentRunner
import com.kairo.agent.agent.AgentStreamEvent
import com.kairo.agent.agent.AndroidAgentTools
import com.kairo.agent.agent.NerdStats
import com.kairo.agent.agent.ToolConfirmationKind
import com.kairo.agent.data.AgentSettings
import com.kairo.agent.data.AgentSettingsStore
import com.kairo.agent.data.ChatHistoryStore
import com.kairo.agent.data.ChatRecord
import com.kairo.agent.data.CustomMacro
import com.kairo.agent.data.MacroStore
import com.kairo.agent.data.MemoryItem
import com.kairo.agent.data.MemoryStore
import com.kairo.agent.data.SavedTurn
import com.kairo.agent.engine.AiCoreModelOption
import com.kairo.agent.engine.CompatibilityChecker
import com.kairo.agent.engine.CompatibilityReport
import com.kairo.agent.engine.GemmaAssistantEngine
import com.kairo.agent.engine.ModelAvailability
import com.kairo.agent.ui.components.extractThinkingFromResponse
import com.kairo.agent.ui.components.isWarningKeySuppressed
import com.kairo.agent.ui.components.toolConfirmationWarningKey
import com.kairo.agent.update.GitHubReleaseNote
import com.kairo.agent.update.PluginUpdateInfo
import com.kairo.agent.update.UpdateCheckResult
import com.kairo.agent.update.UpdateChecker
import com.kairo.agent.update.shouldRunBackgroundPluginCheck
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConversationTurn(
    val id: String = java.util.UUID.randomUUID().toString(),
    val prompt: String,
    val response: String,
    val image: Bitmap? = null,
    val responseImage: Bitmap? = null,
    val actionSummary: String? = null,
    val actionSuccess: Boolean = true,
    val thinkingSteps: List<String> = emptyList(),
    val thinkingText: String = "",
    val isStreaming: Boolean = false,
    val versions: List<String> = if (response.isNotEmpty()) listOf(response) else emptyList(),
    val selectedVersionIndex: Int = 0
)

data class PendingToolConfirmation(
    val toolName: String,
    val detail: String,
    val kind: ToolConfirmationKind = ToolConfirmationKind.DEVICE_ACTION,
    val onDecision: (Boolean) -> Unit
)

data class GemmAHomeState(
    val availability: ModelAvailability = ModelAvailability.CHECKING,
    val availableAiCoreModels: List<AiCoreModelOption> = emptyList(),
    val downloadProgressBytes: Long = 0L,
    val totalDownloadBytes: Long = 0L,
    val isWarmingUp: Boolean = false,
    val statusDetail: String? = null,
    val recentChats: List<ChatRecord> = emptyList(),
    val memories: List<MemoryItem> = emptyList(),
    val customMacros: List<CustomMacro> = emptyList(),
    val activeTurns: List<ConversationTurn> = emptyList(),
    val isGenerating: Boolean = false,
    val selectedPersona: AgentPersona = AgentPersona.DEFAULT,
    val nerdStats: NerdStats? = null,
    val settings: AgentSettings = AgentSettings(),
    val compatibilityReport: CompatibilityReport? = null,
    val isCheckingCompatibility: Boolean = false,
    val healthConnectGranted: Boolean = false,
    val updateStatus: UpdateCheckResult? = null,
    val isCheckingUpdates: Boolean = false,
    val pluginUpdates: Map<String, PluginUpdateInfo> = emptyMap(),
    val isCheckingPluginUpdates: Boolean = false,
    val lastPluginCheckWasUpToDate: Boolean = false,
    val releaseNotes: List<GitHubReleaseNote> = emptyList(),
    val isLoadingReleaseNotes: Boolean = false,
    val releaseNotesError: String? = null,
    val pendingToolConfirmation: PendingToolConfirmation? = null,
    val incognitoMode: Boolean = false,
    val deviceTempC: Float = 0f,
    val thermalLabel: String = "Nominal",
    val isThermallyThrottled: Boolean = false
)

class MainScreenViewModel(
    private val chatHistoryStore: ChatHistoryStore? = null,
    private val memoryStore: MemoryStore? = null,
    private val agentTools: AndroidAgentTools? = null,
    private val settingsStore: AgentSettingsStore? = null,
    private val compatibilityChecker: CompatibilityChecker? = null,
    private val updateChecker: UpdateChecker? = null,
    private val macroStore: MacroStore? = null,
    private val engine: GemmaAssistantEngine = GemmaAssistantEngine(),
    private val isPrimaryChatHost: Boolean = true
) : ViewModel() {

    private val _state = MutableStateFlow(
        GemmAHomeState(settings = settingsStore?.load() ?: AgentSettings())
    )
    val state: StateFlow<GemmAHomeState> = _state.asStateFlow()

    private var activeJob: Job? = null
    private var activeSessionId: String = java.util.UUID.randomUUID().toString()
    private var hasCheckedPluginsThisSession: Boolean = false
    private var lastHardwarePollMs: Long = 0L

    init {
        if (isPrimaryChatHost) {
            refreshStatus()
        }
        refreshChats()
        refreshMemories()
        refreshMacros()
        if (isPrimaryChatHost && _state.value.settings.checkUpdatesOnStartup) {
            checkForUpdates(isStartup = true)
        }
        maybeCheckPluginUpdates(isStartup = true)
        if (isPrimaryChatHost) {
            com.kairo.agent.remote.KairoRemoteBridge.submitPrompt = { prompt ->
                viewModelScope.launch { sendPrompt(prompt) }
            }
            com.kairo.agent.remote.KairoRemoteBridge.getTurnsSnapshot = {
                _state.value.activeTurns.map {
                    com.kairo.agent.remote.RemoteTurnDto(
                        prompt = it.prompt,
                        response = it.response,
                        actionSummary = it.actionSummary,
                        isStreaming = it.isStreaming
                    )
                }
            }
            com.kairo.agent.remote.KairoRemoteBridge.clearChat = {
                viewModelScope.launch { startNewChat() }
            }
            com.kairo.agent.remote.KairoRemoteBridge.isGenerating = {
                _state.value.isGenerating
            }
        }
    }

    fun selectPersona(persona: AgentPersona) {
        _state.update { it.copy(selectedPersona = persona) }
    }

    fun updateSettings(newSettings: AgentSettings) {
        val prev = _state.value.settings
        val profileChanged = newSettings.aiCoreModelProfile != prev.aiCoreModelProfile
        val iconChanged = newSettings.appIconMode != prev.appIconMode || newSettings.appLanguage != prev.appLanguage
        val persistedSettings = settingsStore?.save(newSettings) ?: newSettings
        _state.update { it.copy(settings = persistedSettings) }
        if (iconChanged) {
            settingsStore?.syncLauncherIcon(persistedSettings)
        }
        if (profileChanged) {
            refreshStatus()
        }
    }

    fun reloadSettings() {
        val latest = settingsStore?.load() ?: return
        _state.update { it.copy(settings = latest) }
    }

    fun stopGeneration(stoppedSummary: String = "Stopped.") {
        activeJob?.cancel()
        activeJob = null
        _state.update { state ->
            val updated = state.activeTurns.toMutableList()
            val lastIdx = updated.lastIndex
            if (lastIdx >= 0 && updated[lastIdx].isStreaming) {
                val cur = updated[lastIdx]
                val keptText = cur.response.trim()
                val newVersions = if (keptText.isNotEmpty()) (cur.versions + keptText).distinct() else cur.versions
                updated[lastIdx] = cur.copy(
                    response = keptText,
                    isStreaming = false,
                    actionSummary = cur.actionSummary ?: stoppedSummary,
                    actionSuccess = false,
                    versions = newVersions,
                    selectedVersionIndex = (newVersions.size - 1).coerceAtLeast(0)
                )
            }
            state.copy(
                activeTurns = updated,
                isGenerating = false,
                pendingToolConfirmation = null
            )
        }
    }

    fun runCompatibilityChecks() {
        val checker = compatibilityChecker ?: return
        viewModelScope.launch {
            _state.update { it.copy(isCheckingCompatibility = true) }
            val currentAvailability = _state.value.availability
            val report = checker.runChecks(
                aiCoreAvailability = currentAvailability,
                localEndpointUrl = _state.value.settings.localEndpointUrl
            )
            _state.update {
                it.copy(
                    compatibilityReport = report,
                    healthConnectGranted = report.healthConnectGranted,
                    isCheckingCompatibility = false
                )
            }
        }
    }

    fun checkForUpdates(isStartup: Boolean = false) {
        val checker = updateChecker ?: return
        viewModelScope.launch {
            _state.update { it.copy(isCheckingUpdates = true) }
            val result = checker.checkForUpdates()
            val ignored = _state.value.settings.ignoredUpdateVersion
            val finalResult = if (isStartup && result is UpdateCheckResult.UpdateAvailable && result.latestVersion == ignored) {
                null
            } else {
                result
            }
            _state.update { it.copy(isCheckingUpdates = false, updateStatus = finalResult) }
        }
    }

    fun maybeCheckPluginUpdates(isStartup: Boolean = false) {
        val checker = updateChecker ?: return
        val currentSettings = _state.value.settings
        if (isStartup && hasCheckedPluginsThisSession) return
        val minInterval = if (isStartup) {
            UpdateChecker.PLUGIN_STARTUP_DEDUPE_MS
        } else {
            UpdateChecker.PLUGIN_AUTO_CHECK_INTERVAL_MS
        }
        if (!shouldRunBackgroundPluginCheck(
                autoCheckEnabled = currentSettings.autoCheckPluginUpdates,
                hasPlugins = checker.hasInstalledPlugins(),
                lastCheckMs = currentSettings.lastPluginUpdateCheckMs,
                nowMs = System.currentTimeMillis(),
                minIntervalMs = minInterval
            )
        ) {
            return
        }
        hasCheckedPluginsThisSession = true
        checkPluginUpdates(isBackground = true)
    }

    fun checkPluginUpdates(isBackground: Boolean = false) {
        val checker = updateChecker ?: return
        if (_state.value.isCheckingPluginUpdates) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isCheckingPluginUpdates = true,
                    lastPluginCheckWasUpToDate = if (isBackground) it.lastPluginCheckWasUpToDate else false
                )
            }
            val found = checker.checkInstalledPluginUpdates()
            val nowMs = System.currentTimeMillis()
            val updatedSettings = _state.value.settings.copy(lastPluginUpdateCheckMs = nowMs)
            val persistedSettings = settingsStore?.save(updatedSettings) ?: updatedSettings
            if (isBackground && found.isNotEmpty()) {
                checker.notifyPluginUpdates(found)
            }
            _state.update {
                it.copy(
                    settings = persistedSettings,
                    pluginUpdates = found.associateBy { upd -> upd.packageName },
                    isCheckingPluginUpdates = false,
                    lastPluginCheckWasUpToDate = !isBackground && found.isEmpty()
                )
            }
        }
    }

    fun verifyPendingUpdatesOnForeground(context: android.content.Context) {
        val pending = com.kairo.agent.update.PendingUpdateTracker.getPendingDownloads(context)
        val currentPluginUpdates = _state.value.pluginUpdates
        val currentAppUpdate = _state.value.updateStatus as? UpdateCheckResult.UpdateAvailable
        if (pending.isEmpty() && currentPluginUpdates.isEmpty() && currentAppUpdate == null) return

        var pluginChanged = false
        val remainingPlugins = currentPluginUpdates.toMutableMap()

        pending.forEach { (pkg, targetVersion) ->
            val installed = com.kairo.agent.update.PendingUpdateTracker.getInstalledVersionName(context, pkg)
            if (installed != null && com.kairo.agent.update.PendingUpdateTracker.isInstalledAtLeast(context, pkg, targetVersion)) {
                com.kairo.agent.update.PendingUpdateTracker.markVerifiedInstalled(context, pkg, installed)
                if (remainingPlugins.remove(pkg) != null) pluginChanged = true
            }
        }
        currentPluginUpdates.forEach { (pkg, info) ->
            if (com.kairo.agent.update.PendingUpdateTracker.isInstalledAtLeast(context, pkg, info.latestVersion)) {
                remainingPlugins.remove(pkg)
                pluginChanged = true
            }
        }

        val appResolved = currentAppUpdate != null &&
            com.kairo.agent.update.PendingUpdateTracker.isInstalledAtLeast(
                context,
                context.packageName,
                currentAppUpdate.latestVersion
            )

        if (pluginChanged || appResolved) {
            _state.update {
                it.copy(
                    pluginUpdates = remainingPlugins,
                    updateStatus = if (appResolved) null else it.updateStatus
                )
            }
        }
    }

    fun fetchReleaseNotes() {
        val checker = updateChecker ?: return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingReleaseNotes = true, releaseNotesError = null) }
            checker.fetchReleaseNotes()
                .onSuccess { notes ->
                    _state.update { it.copy(isLoadingReleaseNotes = false, releaseNotes = notes) }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            isLoadingReleaseNotes = false,
                            releaseNotesError = err.localizedMessage ?: "Failed to load release notes."
                        )
                    }
                }
        }
    }

    fun completeOnboarding(userName: String = "") {
        if (userName.isNotBlank()) {
            addMemory("The user's name is ${userName.trim()}")
        }
        updateSettings(_state.value.settings.copy(hasCompletedOnboarding = true))
    }

    fun refreshChats() {
        val chats = chatHistoryStore?.loadChats().orEmpty()
        _state.update { it.copy(recentChats = chats) }
    }

    fun deleteChat(id: String) {
        chatHistoryStore?.deleteChat(id)
        refreshChats()
    }

    fun clearChats() {
        chatHistoryStore?.clearChats()
        _state.update { it.copy(recentChats = emptyList()) }
    }

    fun refreshMemories() {
        viewModelScope.launch {
            val items = memoryStore?.loadMemories().orEmpty()
            _state.update { it.copy(memories = items) }
        }
    }

    fun addMemory(fact: String) {
        if (_state.value.incognitoMode) return
        viewModelScope.launch {
            if (memoryStore?.addUserConfirmedFact(fact) == true) {
                refreshMemories()
            }
        }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch {
            memoryStore?.deleteMemory(id)
            refreshMemories()
        }
    }

    fun clearMemories() {
        viewModelScope.launch {
            memoryStore?.clearMemories()
            _state.update { it.copy(memories = emptyList()) }
        }
    }

    fun refreshMacros() {
        val loaded = macroStore?.loadMacros().orEmpty()
        _state.update { it.copy(customMacros = loaded) }
    }

    fun saveMacro(macro: CustomMacro) {
        val updated = macroStore?.upsertMacro(macro) ?: return
        _state.update { it.copy(customMacros = updated) }
    }

    fun deleteMacro(id: String) {
        val updated = macroStore?.deleteMacro(id) ?: return
        _state.update { it.copy(customMacros = updated) }
    }

    fun toggleIncognitoMode() {
        _state.update { it.copy(incognitoMode = !it.incognitoMode) }
    }

    fun startNewChat(incognito: Boolean = false) {
        activeJob?.cancel()
        activeSessionId = java.util.UUID.randomUUID().toString()
        _state.update {
            it.copy(
                activeTurns = emptyList(),
                isGenerating = false,
                statusDetail = null,
                nerdStats = null,
                incognitoMode = incognito
            )
        }
    }

    fun selectTurnVersion(turnIndex: Int, versionIndex: Int) {
        _state.update { state ->
            val updated = state.activeTurns.toMutableList()
            val turn = updated.getOrNull(turnIndex) ?: return@update state
            val clamped = versionIndex.coerceIn(0, (turn.versions.size - 1).coerceAtLeast(0))
            val text = turn.versions.getOrElse(clamped) { turn.response }
            updated[turnIndex] = turn.copy(response = text, selectedVersionIndex = clamped)
            state.copy(activeTurns = updated)
        }
        persistActiveSession()
    }

    private fun persistActiveSession() {
        if (_state.value.incognitoMode) return
        val turns = _state.value.activeTurns
        if (turns.isEmpty()) return
        chatHistoryStore?.saveSessionTurns(
            turns = turns.map { t ->
                SavedTurn(
                    prompt = t.prompt,
                    response = t.response,
                    actionSummary = t.actionSummary,
                    versions = t.versions.ifEmpty { if (t.response.isNotEmpty()) listOf(t.response) else emptyList() },
                    selectedVersionIndex = t.selectedVersionIndex
                )
            },
            sessionId = activeSessionId
        )
        refreshChats()
    }

    fun consumeOverlayHandoff() {
        val handoff = com.kairo.agent.data.OverlayHandoffHolder.consumeTurns() ?: return
        activeJob?.cancel()
        activeSessionId = java.util.UUID.randomUUID().toString()
        _state.update {
            it.copy(
                activeTurns = handoff.map { h ->
                    ConversationTurn(
                        prompt = h.prompt,
                        response = h.response,
                        image = h.image,
                        actionSummary = h.actionSummary,
                        actionSuccess = true,
                        isStreaming = false
                    )
                },
                isGenerating = false,
                statusDetail = null,
                incognitoMode = false
            )
        }
    }

    fun regenerateTurn(turnIndex: Int) {
        val turn = _state.value.activeTurns.getOrNull(turnIndex) ?: return
        sendPrompt(userPrompt = turn.prompt, image = turn.image, replaceTurnIndex = turnIndex)
    }

    fun loadChatIntoView(record: ChatRecord) {
        activeJob?.cancel()
        activeSessionId = record.id
        val loadedTurns = if (record.turns.isNotEmpty()) {
            record.turns.map { t ->
                ConversationTurn(
                    prompt = t.prompt,
                    response = t.response,
                    actionSummary = t.actionSummary,
                    actionSuccess = true,
                    isStreaming = false,
                    versions = t.versions.ifEmpty { if (t.response.isNotEmpty()) listOf(t.response) else emptyList() },
                    selectedVersionIndex = t.selectedVersionIndex
                )
            }
        } else {
            listOf(
                ConversationTurn(
                    prompt = record.prompt,
                    response = record.response,
                    actionSummary = record.actionSummary,
                    actionSuccess = true,
                    isStreaming = false
                )
            )
        }
        _state.update {
            it.copy(
                activeTurns = loadedTurns,
                isGenerating = false,
                statusDetail = null,
                incognitoMode = false
            )
        }
    }

    private fun finalizeInFlightTurns(turns: List<ConversationTurn>): List<ConversationTurn> =
        turns.map { t ->
            if (t.isStreaming) {
                val kept = t.response.trim()
                val nextVersions = if (kept.isNotEmpty()) (t.versions + kept).distinct() else t.versions
                t.copy(
                    isStreaming = false,
                    response = kept,
                    versions = nextVersions,
                    selectedVersionIndex = (nextVersions.size - 1).coerceAtLeast(0)
                )
            } else {
                t
            }
        }

    fun sendPrompt(
        userPrompt: String,
        image: Bitmap? = null,
        thinkHarder: Boolean = false,
        replaceTurnIndex: Int? = null,
        documentContext: String? = null
    ) {
        val trimmed = userPrompt.trim()
        if (trimmed.isEmpty() && image == null) return
        val effectivePrompt = trimmed.ifEmpty { "Describe this image." }

        // Fun local Easter eggs
        val lower = effectivePrompt.lowercase()
        val easterReply = when (lower) {
            "/about" -> "✦ **Kairo** — 100% on-device AI agent powered by Gemma 4 via Android AICore.\nCreated by **DaManMikey** (`https://damanmikey.me/`)."
            "konami", "up up down down left right left right b a" -> "🎮 **30 extra local neurons unlocked!** Still 100% private, still zero cloud servers. Shoutout to **DaManMikey**!"
            "/ping" -> "⚡ **Pong! 0ms** — running locally on your device's silicon."
            "/matrix" -> "🕶️ **There is no cloud.** Only local weights, right here on your phone."
            "/coffee" -> "☕ **Local inference runs on battery, not caffeine.**"
            else -> null
        }
        if (easterReply != null) {
            activeJob?.cancel()
            activeJob = null
            _state.update {
                it.copy(
                    activeTurns = finalizeInFlightTurns(it.activeTurns) + ConversationTurn(
                        prompt = effectivePrompt,
                        response = easterReply,
                        actionSummary = "Easter egg unlocked",
                        actionSuccess = true,
                        isStreaming = false
                    ),
                    isGenerating = false,
                    pendingToolConfirmation = null
                )
            }
            return
        }

        activeJob?.cancel()
        val existingTurns = finalizeInFlightTurns(_state.value.activeTurns)
        val regenIdx = replaceTurnIndex?.takeIf { it in existingTurns.indices }
        val historySnapshot = (if (regenIdx != null) existingTurns.take(regenIdx) else existingTurns)
            .filter { !it.isStreaming && it.response.isNotBlank() }
            .map { it.prompt to it.response }
        val targetTurnId = if (regenIdx != null) existingTurns[regenIdx].id else java.util.UUID.randomUUID().toString()
        val currentPersona = _state.value.selectedPersona
        val currentSettings = _state.value.settings
        val isIncognito = _state.value.incognitoMode

        _state.update { state ->
            val cleanTurns = finalizeInFlightTurns(state.activeTurns)
            val updatedList = if (regenIdx != null && regenIdx in cleanTurns.indices) {
                cleanTurns.toMutableList().apply {
                    this[regenIdx] = this[regenIdx].copy(
                        response = "",
                        isStreaming = true,
                        actionSummary = null
                    )
                }
            } else {
                cleanTurns + ConversationTurn(
                    id = targetTurnId,
                    prompt = effectivePrompt,
                    response = "",
                    image = image,
                    isStreaming = true
                )
            }
            state.copy(
                activeTurns = updatedList,
                isGenerating = true,
                statusDetail = null
            )
        }

        val runner = agentTools?.let { AgentRunner(engine, it) }

        activeJob = viewModelScope.launch {
            if (runner == null) {
                val rawBuilder = StringBuilder()
                engine.streamResponse(userQuery = effectivePrompt, image = image, thinkHarder = thinkHarder, settings = currentSettings)
                    .catch { error ->
                        _state.update { state ->
                            val updatedTurns = state.activeTurns.toMutableList()
                            val idx = updatedTurns.indexOfFirst { it.id == targetTurnId }
                            if (idx >= 0) {
                                updatedTurns[idx] = updatedTurns[idx].copy(
                                    isStreaming = false,
                                    response = updatedTurns[idx].response.ifEmpty {
                                        error.localizedMessage ?: "Failed to generate response."
                                    }
                                )
                            }
                            state.copy(activeTurns = updatedTurns, isGenerating = false, statusDetail = error.localizedMessage)
                        }
                    }
                    .onCompletion { cause ->
                        if (cause == null) {
                            val finalReply = rawBuilder.toString().trim()
                            _state.update { state ->
                                val updatedTurns = state.activeTurns.toMutableList()
                                val idx = updatedTurns.indexOfFirst { it.id == targetTurnId }
                                if (idx >= 0) {
                                    updatedTurns[idx] = updatedTurns[idx].copy(response = finalReply, isStreaming = false)
                                }
                                state.copy(activeTurns = updatedTurns, isGenerating = false)
                            }
                            chatHistoryStore?.saveChat(prompt = effectivePrompt, response = finalReply, actionSummary = null)
                            refreshChats()
                        }
                    }
                    .collect { chunk ->
                        rawBuilder.append(chunk)
                        _state.update { state ->
                            val updatedTurns = state.activeTurns.toMutableList()
                            val idx = updatedTurns.indexOfFirst { it.id == targetTurnId }
                            if (idx >= 0) {
                                updatedTurns[idx] = updatedTurns[idx].copy(response = rawBuilder.toString())
                            }
                            state.copy(activeTurns = updatedTurns)
                        }
                    }
                return@launch
            }

            runner.run(
                userPrompt = effectivePrompt,
                image = image,
                screenText = documentContext,
                conversationHistory = historySnapshot,
                persona = currentPersona,
                thinkHarder = thinkHarder,
                settings = currentSettings,
                incognito = isIncognito,
                confirmToolAction = { toolName, detail, kind ->
                    val latestSuppressed = settingsStore?.load()?.suppressedExternalWarnings
                        ?: _state.value.settings.suppressedExternalWarnings
                    val warnKey = toolConfirmationWarningKey(kind)
                    if (warnKey != null && isWarningKeySuppressed(latestSuppressed, warnKey)) {
                        true
                    } else {
                        val deferred = CompletableDeferred<Boolean>()
                        _state.update {
                            it.copy(
                                pendingToolConfirmation = PendingToolConfirmation(
                                    toolName = toolName,
                                    detail = detail,
                                    kind = kind,
                                    onDecision = { allowed ->
                                        reloadSettings()
                                        _state.update { s -> s.copy(pendingToolConfirmation = null) }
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
                    _state.update { state ->
                        val updatedTurns = state.activeTurns.toMutableList()
                        val idx = updatedTurns.indexOfFirst { it.id == targetTurnId }
                        if (idx >= 0) {
                            updatedTurns[idx] = updatedTurns[idx].copy(
                                isStreaming = false,
                                response = updatedTurns[idx].response.ifEmpty {
                                    error.localizedMessage ?: "Failed to generate response."
                                }
                            )
                        }
                        state.copy(
                            activeTurns = updatedTurns,
                            isGenerating = false,
                            statusDetail = error.localizedMessage
                        )
                    }
                }
                .collect { event ->
                    when (event) {
                        is AgentStreamEvent.PartialText -> {
                            val nowMs = System.currentTimeMillis()
                            val hw = if (nowMs - lastHardwarePollMs >= 1500L) {
                                lastHardwarePollMs = nowMs
                                compatibilityChecker?.getHardwareState()
                            } else null
                            _state.update { state ->
                                val updatedTurns = state.activeTurns.toMutableList()
                                val idx = updatedTurns.indexOfFirst { it.id == targetTurnId }
                                if (idx >= 0) {
                                    val extracted = extractThinkingFromResponse(event.text)
                                    val prev = updatedTurns[idx]
                                    updatedTurns[idx] = prev.copy(
                                        response = extracted.visibleResponse,
                                        thinkingText = extracted.thinkingText.ifBlank { prev.thinkingText }
                                    )
                                }
                                state.copy(
                                    activeTurns = updatedTurns,
                                    nerdStats = event.stats,
                                    deviceTempC = hw?.batteryTempC ?: state.deviceTempC,
                                    thermalLabel = hw?.thermalLabel ?: state.thermalLabel,
                                    isThermallyThrottled = hw?.isThermallyThrottled ?: state.isThermallyThrottled
                                )
                            }
                        }
                        is AgentStreamEvent.RunningTool -> {
                            _state.update { state ->
                                val updatedTurns = state.activeTurns.toMutableList()
                                val idx = updatedTurns.indexOfFirst { it.id == targetTurnId }
                                if (idx >= 0) {
                                    val prev = updatedTurns[idx]
                                    val stepLabel = "Running ${event.toolName.replace('_', ' ')}…"
                                    val nextSteps = if (prev.thinkingSteps.lastOrNull() == stepLabel) {
                                        prev.thinkingSteps
                                    } else {
                                        prev.thinkingSteps + stepLabel
                                    }
                                    updatedTurns[idx] = prev.copy(
                                        actionSummary = stepLabel,
                                        actionSuccess = true,
                                        thinkingSteps = nextSteps
                                    )
                                }
                                state.copy(activeTurns = updatedTurns)
                            }
                        }
                        is AgentStreamEvent.ToolCompleted -> {
                            _state.update { state ->
                                val updatedTurns = state.activeTurns.toMutableList()
                                val idx = updatedTurns.indexOfFirst { it.id == targetTurnId }
                                if (idx >= 0) {
                                    val prev = updatedTurns[idx]
                                    val stepLabel = "${if (event.success) "✓" else "✕"} ${event.summary}"
                                    updatedTurns[idx] = prev.copy(
                                        actionSummary = event.summary,
                                        actionSuccess = event.success,
                                        thinkingSteps = prev.thinkingSteps + stepLabel
                                    )
                                }
                                state.copy(activeTurns = updatedTurns)
                            }
                        }
                        is AgentStreamEvent.Finished -> {
                            _state.update { state ->
                                val updatedTurns = state.activeTurns.toMutableList()
                                val idx = updatedTurns.indexOfFirst { it.id == targetTurnId }
                                if (idx >= 0) {
                                    val prevTurn = updatedTurns[idx]
                                    val extracted = extractThinkingFromResponse(event.finalText)
                                    val finalVisible = extracted.visibleResponse.ifBlank { event.finalText }
                                    val newVersions = (prevTurn.versions + finalVisible).distinct()
                                    updatedTurns[idx] = prevTurn.copy(
                                        response = finalVisible,
                                        thinkingText = extracted.thinkingText.ifBlank { prevTurn.thinkingText },
                                        responseImage = event.attachedImage,
                                        actionSummary = event.actionSummary,
                                        actionSuccess = event.actionSuccess,
                                        isStreaming = false,
                                        versions = newVersions,
                                        selectedVersionIndex = (newVersions.size - 1).coerceAtLeast(0)
                                    )
                                }
                                state.copy(
                                    activeTurns = updatedTurns,
                                    isGenerating = false,
                                    nerdStats = event.stats
                                )
                            }
                            if (!_state.value.incognitoMode) {
                                persistActiveSession()
                                refreshMemories()
                            }
                        }
                    }
                }
        }
    }

    fun refreshStatus() {
        viewModelScope.launch {
            _state.update { it.copy(availability = ModelAvailability.CHECKING, statusDetail = null) }
            val profile = _state.value.settings.aiCoreModelProfile
            val models = engine.discoverAiCoreModels()
            val status = engine.queryAvailability(profile)
            _state.update { it.copy(availability = status, availableAiCoreModels = models) }
            if (status == ModelAvailability.AVAILABLE) {
                engine.warmupModel(profile)
            }
            runCompatibilityChecks()
        }
    }

    companion object {
        fun create(context: android.content.Context, isPrimaryChatHost: Boolean = true): MainScreenViewModel {
            val appCtx = context.applicationContext
            val memoryStore = MemoryStore(appCtx)
            return MainScreenViewModel(
                chatHistoryStore = ChatHistoryStore(appCtx),
                memoryStore = memoryStore,
                agentTools = AndroidAgentTools(appCtx, memoryStore),
                settingsStore = AgentSettingsStore(appCtx),
                compatibilityChecker = CompatibilityChecker(appCtx),
                updateChecker = UpdateChecker(appCtx),
                macroStore = MacroStore(appCtx),
                isPrimaryChatHost = isPrimaryChatHost
            )
        }
    }

    fun downloadModel() {
        viewModelScope.launch {
            val profile = _state.value.settings.aiCoreModelProfile
            _state.update { it.copy(availability = ModelAvailability.DOWNLOADING, statusDetail = "Starting download...") }
            engine.downloadModel(profile)
                .catch { error ->
                    _state.update {
                        it.copy(
                            availability = ModelAvailability.UNAVAILABLE,
                            statusDetail = error.localizedMessage ?: "Download failed."
                        )
                    }
                }
                .collect { downloadStatus ->
                    when (downloadStatus) {
                        is DownloadStatus.DownloadStarted -> {
                            _state.update {
                                it.copy(
                                    availability = ModelAvailability.DOWNLOADING,
                                    totalDownloadBytes = downloadStatus.bytesToDownload,
                                    statusDetail = "Downloading Gemma 4..."
                                )
                            }
                        }
                        is DownloadStatus.DownloadProgress -> {
                            _state.update {
                                it.copy(
                                    availability = ModelAvailability.DOWNLOADING,
                                    downloadProgressBytes = downloadStatus.totalBytesDownloaded
                                )
                            }
                        }
                        DownloadStatus.DownloadCompleted -> {
                            _state.update {
                                it.copy(
                                    availability = ModelAvailability.AVAILABLE,
                                    statusDetail = "Gemma 4 is ready on-device."
                                )
                            }
                        }
                        is DownloadStatus.DownloadFailed -> {
                            _state.update {
                                it.copy(
                                    availability = ModelAvailability.UNAVAILABLE,
                                    statusDetail = downloadStatus.e.localizedMessage ?: "Download failed."
                                )
                            }
                        }
                    }
                }
        }
    }

    fun warmupModel() {
        viewModelScope.launch {
            _state.update { it.copy(isWarmingUp = true, statusDetail = "Warming up Gemma 4 in AICore...") }
            engine.warmupModel(_state.value.settings.aiCoreModelProfile)
            _state.update { it.copy(isWarmingUp = false, statusDetail = "Model warmed up and ready.") }
        }
    }

    override fun onCleared() {
        activeJob?.cancel()
        engine.shutdown()
    }
}
