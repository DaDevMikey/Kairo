package com.kairo.agent.agent

import android.graphics.Bitmap
import com.kairo.agent.data.AgentSettings
import com.kairo.agent.data.EngineBackendMode
import com.kairo.agent.engine.GemmaAssistantEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

data class NerdStats(
    val tokensPerSec: Float = 0f,
    val ttftMs: Long = 0L,
    val ramUsedMb: Long = 0L
)

sealed interface AgentStreamEvent {
    data class PartialText(val text: String, val stats: NerdStats) : AgentStreamEvent
    data class RunningTool(val toolName: String) : AgentStreamEvent
    data class ToolCompleted(val summary: String, val success: Boolean) : AgentStreamEvent
    data class Finished(
        val finalText: String,
        val actionSummary: String?,
        val actionSuccess: Boolean,
        val stats: NerdStats,
        val attachedImage: Bitmap? = null
    ) : AgentStreamEvent
}

/**
 * Runs a multi-turn, two-step on-device agent loop with:
 * - Conversation history retention
 * - Persona switching
 * - Automatic <memory> extraction
 * - Live tok/s, TTFT, and RAM stats
 */
class AgentRunner(
    private val engine: GemmaAssistantEngine,
    private val tools: AndroidAgentTools
) {
    fun run(
        userPrompt: String,
        image: Bitmap? = null,
        screenText: String? = null,
        conversationHistory: List<Pair<String, String>> = emptyList(),
        persona: AgentPersona = AgentPersona.DEFAULT,
        thinkHarder: Boolean = false,
        settings: AgentSettings = AgentSettings(),
        incognito: Boolean = false,
        confirmDangerousTool: (suspend (toolName: String, detail: String) -> Boolean)? = null,
        confirmToolAction: (suspend (toolName: String, detail: String, kind: ToolConfirmationKind) -> Boolean)? = null,
        unattendedToolAllowlist: Set<String> = emptySet()
    ): Flow<AgentStreamEvent> = flow {
        val startMs = System.currentTimeMillis()
        var firstTokenMs = 0L
        var chunkCount = 0
        val pluginPromptPolicy = tools.createPluginPromptPolicy(userPrompt)
        val modelImage = image.takeUnless { pluginPromptPolicy.isolatesPrivateContext }

        val route = classifyIntent(userPrompt, !screenText.isNullOrBlank())
        val baseRoutedPrompt = when (route) {
            MicroAgentRoute.TOOL_ACTION -> "$userPrompt\n[Router: Focus on accurate JSON tool-calling.]"
            MicroAgentRoute.SUMMARIZE -> "$userPrompt\n[Router: Focus on concise, structured summarization.]"
            MicroAgentRoute.MEMORY_QUERY -> "$userPrompt\n[Router: Check local memory/ephemeral clipboard if relevant.]"
            MicroAgentRoute.GENERAL -> userPrompt
        }

        val isComplex = userPrompt.split(Regex("\\s+")).count { it.isNotEmpty() } >= 10 ||
            userPrompt.lowercase().containsAny("compare", "plan", "analyze", "step by step", "pros and cons")
        val routedPrompt = if (settings.multiAgentEnabled && isComplex) {
            emit(AgentStreamEvent.RunningTool("multi_agent_planner"))
            val plannerNotes = StringBuilder()
            engine.streamResponse(
                userQuery = "You are Kairo Planner Sub-Agent. Briefly list 3 concise steps or key angles to answer this user request accurately:\n$userPrompt",
                thinkHarder = false,
                settings = settings
            ).collect { chunk -> plannerNotes.append(chunk) }
            emit(AgentStreamEvent.ToolCompleted("Planner sub-agent shared 3-step brief", true))
            "$baseRoutedPrompt\n[Planner Sub-Agent Brief: ${plannerNotes.toString().take(500)}]"
        } else {
            baseRoutedPrompt
        }

        val initialPrompt = tools.buildAgentPrompt(
            userMessage = routedPrompt,
            screenText = screenText,
            conversationHistory = conversationHistory,
            persona = persona,
            rootPowerMode = settings.rootPowerMode,
            preferredLanguage = settings.preferredLanguage,
            incognito = incognito,
            pluginPromptPolicy = pluginPromptPolicy
        )
        val firstTurnRaw = StringBuilder()

        engine.streamResponse(
            userQuery = initialPrompt,
            image = modelImage,
            thinkHarder = thinkHarder,
            settings = settings
        ).collect { chunk ->
            if (firstTokenMs == 0L) firstTokenMs = System.currentTimeMillis()
            chunkCount += chunk.split(Regex("\\s+")).count { it.isNotEmpty() }.coerceAtLeast(1)
            firstTurnRaw.append(chunk)
            val visible = tools.stripToolCallMarkup(firstTurnRaw.toString())
            if (visible.isNotEmpty() && !tools.hasToolCall(firstTurnRaw.toString())) {
                emit(AgentStreamEvent.PartialText(visible, computeStats(startMs, firstTokenMs, chunkCount)))
            }
        }

        val rawOutput = firstTurnRaw.toString()
        val autoSavedMemories = if (incognito || pluginPromptPolicy.isolatesPrivateContext) {
            emptyList()
        } else {
            tools.extractAndSaveMemories(rawOutput)
        }

        if (!tools.hasToolCall(rawOutput)) {
            val clean = tools.stripToolCallMarkup(rawOutput)
                .ifBlank {
                    if (autoSavedMemories.isNotEmpty()) "Got it — I've remembered that (${autoSavedMemories.first()})."
                    else "I didn't receive a response from the model for that prompt. Try rephrasing or tapping Regenerate."
                }
            val memSummary = if (autoSavedMemories.isNotEmpty()) "Remembered: ${autoSavedMemories.first()}" else null
            emit(
                AgentStreamEvent.Finished(
                    finalText = clean,
                    actionSummary = memSummary,
                    actionSuccess = true,
                    stats = computeStats(startMs, firstTokenMs, chunkCount)
                )
            )
            return@flow
        }

        suspend fun confirmIfNeeded(toolName: String, rawCallOutput: String): Boolean {
            val kind = tools.classifyConfirmation(toolName, rawCallOutput)
            if (confirmToolAction == null && confirmDangerousTool == null) {
                return isUnattendedToolAllowed(toolName, kind, unattendedToolAllowlist)
            }
            if (kind == null) return true
            val friendly = tools.formatFriendlyToolDescription(toolName, rawCallOutput)
            val detail = if (kind == ToolConfirmationKind.SENSITIVE_DATA && settings.backendMode == EngineBackendMode.CLOUD_AI) {
                buildCloudSensitiveDataConfirmationDetail(
                    toolName = toolName,
                    actionDescription = friendly,
                    endpointUrl = settings.cloudEndpointUrl,
                    userPurpose = userPrompt
                )
            } else {
                friendly
            }
            return when {
                confirmToolAction != null -> confirmToolAction(toolName, detail, kind)
                confirmDangerousTool != null -> confirmDangerousTool(toolName, detail)
                else -> false
            }
        }

        val detectedTool = tools.extractToolName(rawOutput) ?: "action"
        if (!confirmIfNeeded(detectedTool, rawOutput)) {
            emit(
                AgentStreamEvent.Finished(
                    finalText = "Cancelled `$detectedTool` before execution.",
                    actionSummary = "Cancelled: $detectedTool",
                    actionSuccess = false,
                    stats = computeStats(startMs, firstTokenMs, chunkCount)
                )
            )
            return@flow
        }
        emit(AgentStreamEvent.RunningTool(detectedTool))

        var actionResult = tools.executeFromModelOutput(
            rawOutput = rawOutput,
            attachedImage = modelImage,
            rootPowerMode = settings.rootPowerMode,
            pluginPromptPolicy = pluginPromptPolicy
        )

        // Self-healing retry loop: if a tool call fails, feed the error back once so Kairo can course-correct
        if (!actionResult.success) {
            val retryPrompt = tools.buildFollowUpPrompt(
                userMessage = "$userPrompt\n[System: Previous tool `${actionResult.toolName ?: detectedTool}` failed with: ${actionResult.summary ?: actionResult.resultData}. Course-correct with another tool call if possible, or explain clearly.]",
                toolName = actionResult.toolName ?: detectedTool,
                toolResult = actionResult.resultData ?: actionResult.summary.orEmpty(),
                success = false,
                persona = persona
            )
            val retryRaw = StringBuilder()
            engine.streamResponse(
                userQuery = retryPrompt,
                thinkHarder = thinkHarder,
                settings = settings
            ).collect { chunk -> retryRaw.append(chunk) }
            val retryStr = retryRaw.toString()
            if (tools.hasToolCall(retryStr)) {
                val retryTool = tools.extractToolName(retryStr) ?: "action"
                if (!confirmIfNeeded(retryTool, retryStr)) {
                    emit(
                        AgentStreamEvent.Finished(
                            finalText = "Cancelled `$retryTool` before execution.",
                            actionSummary = "Cancelled: $retryTool",
                            actionSuccess = false,
                            stats = computeStats(startMs, firstTokenMs, chunkCount)
                        )
                    )
                    return@flow
                }
                emit(AgentStreamEvent.RunningTool(retryTool))
                actionResult = tools.executeFromModelOutput(
                    rawOutput = retryStr,
                    attachedImage = modelImage,
                    rootPowerMode = settings.rootPowerMode,
                    pluginPromptPolicy = pluginPromptPolicy
                )
            } else if (retryStr.isNotBlank()) {
                val cleaned = tools.stripToolCallMarkup(retryStr)
                if (cleaned.isNotBlank()) {
                    emit(
                        AgentStreamEvent.Finished(
                            finalText = cleaned,
                            actionSummary = actionResult.summary,
                            actionSuccess = actionResult.success,
                            stats = computeStats(startMs, firstTokenMs, chunkCount)
                        )
                    )
                    return@flow
                }
            }
        }
        val summary = actionResult.summary
        if (summary != null) {
            emit(AgentStreamEvent.ToolCompleted(summary = summary, success = actionResult.success))
        }

        val followUpPrompt = tools.buildFollowUpPrompt(
            userMessage = userPrompt,
            toolName = actionResult.toolName ?: detectedTool,
            toolResult = actionResult.resultData ?: summary.orEmpty(),
            success = actionResult.success,
            persona = persona
        )

        val secondTurnRaw = StringBuilder()
        engine.streamResponse(
            userQuery = followUpPrompt,
            thinkHarder = thinkHarder,
            settings = settings
        ).collect { chunk ->
            if (firstTokenMs == 0L) firstTokenMs = System.currentTimeMillis()
            chunkCount += chunk.split(Regex("\\s+")).count { it.isNotEmpty() }.coerceAtLeast(1)
            secondTurnRaw.append(chunk)
            val visible = tools.stripToolCallMarkup(secondTurnRaw.toString())
            if (visible.isNotEmpty()) {
                emit(AgentStreamEvent.PartialText(visible, computeStats(startMs, firstTokenMs, chunkCount)))
            }
        }

        val finalClean = tools.stripToolCallMarkup(secondTurnRaw.toString())
            .ifBlank { tools.stripToolCallMarkup(rawOutput) }
            .ifBlank { actionResult.resultData?.takeIf { it.isNotBlank() } ?: summary.orEmpty() }
            .ifBlank { "Done." }

        emit(
            AgentStreamEvent.Finished(
                finalText = finalClean,
                actionSummary = summary,
                actionSuccess = actionResult.success,
                stats = computeStats(startMs, firstTokenMs, chunkCount),
                attachedImage = actionResult.attachedBitmap
            )
        )
    }

    private fun computeStats(startMs: Long, firstTokenMs: Long, tokens: Int): NerdStats {
        val now = System.currentTimeMillis()
        val elapsedSec = ((now - startMs).coerceAtLeast(1L)) / 1000f
        val ttft = if (firstTokenMs > 0L) (firstTokenMs - startMs).coerceAtLeast(0L) else 0L
        val rt = Runtime.getRuntime()
        val ramMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        return NerdStats(
            tokensPerSec = tokens / elapsedSec,
            ttftMs = ttft,
            ramUsedMb = ramMb
        )
    }

    private fun classifyIntent(prompt: String, hasScreenText: Boolean): MicroAgentRoute {
        val lower = prompt.lowercase()
        return when {
            lower.containsAny("copied", "clipboard", "earlier", "remember", "forgot") -> MicroAgentRoute.MEMORY_QUERY
            lower.containsAny("summarize", "summary", "tldr", "tl;dr", "catch up") || hasScreenText -> MicroAgentRoute.SUMMARIZE
            lower.containsAny("call ", "text ", "open ", "alarm", "timer", "calculate", "python", "weather", "search", "time") -> MicroAgentRoute.TOOL_ACTION
            else -> MicroAgentRoute.GENERAL
        }
    }

    private fun String.containsAny(vararg needles: String): Boolean = needles.any { this.contains(it) }

    private enum class MicroAgentRoute { TOOL_ACTION, SUMMARIZE, MEMORY_QUERY, GENERAL }
}

internal fun canProceedWithoutToolConfirmation(
    kind: ToolConfirmationKind,
    backendMode: EngineBackendMode
): Boolean = kind != ToolConfirmationKind.SENSITIVE_DATA || backendMode != EngineBackendMode.CLOUD_AI

internal fun buildCloudSensitiveDataConfirmationDetail(
    toolName: String,
    actionDescription: String,
    endpointUrl: String,
    userPurpose: String
): String {
    val endpoint = endpointUrl.trim().ifBlank { "the configured cloud endpoint" }
    val purpose = userPurpose.trim()
        .replace(Regex("\\s+"), " ")
        .ifBlank { "the current request" }
        .take(240)
    return "$actionDescription using `$toolName`, then send the result to the Cloud AI endpoint:\n" +
        "$endpoint\n\nPurpose: answer your request \"$purpose\""
}

internal fun isUnattendedToolAllowed(
    toolName: String,
    confirmationKind: ToolConfirmationKind?,
    allowlist: Set<String>
): Boolean = confirmationKind == null && toolName in allowlist
