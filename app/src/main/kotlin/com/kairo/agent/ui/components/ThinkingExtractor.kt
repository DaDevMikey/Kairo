package com.kairo.agent.ui.components

data class ExtractedThinking(
    val thinkingText: String,
    val visibleResponse: String,
    val isThinkingOpen: Boolean = false
)

private val THINK_OPEN_REGEX = Regex("<(think|thought)>", RegexOption.IGNORE_CASE)
private val THINK_CLOSE_REGEX = Regex("</think>", RegexOption.IGNORE_CASE)
private val THOUGHT_CLOSE_REGEX = Regex("</thought>", RegexOption.IGNORE_CASE)

/**
 * Separates `<think>...</think>` or `<thought>...</thought>` reasoning blocks
 * (including still-streaming unclosed tags) from the user-facing response.
 */
fun extractThinkingFromResponse(raw: String): ExtractedThinking {
    if (raw.isEmpty()) return ExtractedThinking("", "", false)
    val openMatch = THINK_OPEN_REGEX.find(raw)
        ?: return ExtractedThinking("", raw, false)
    val closeRegex = if (openMatch.groupValues[1].equals("think", ignoreCase = true)) {
        THINK_CLOSE_REGEX
    } else {
        THOUGHT_CLOSE_REGEX
    }
    val closeMatch = closeRegex.find(raw, openMatch.range.last + 1)
    val prefix = raw.substring(0, openMatch.range.first).trim()
    if (closeMatch == null) {
        val partialThink = raw.substring(openMatch.range.last + 1).trim()
        return ExtractedThinking(
            thinkingText = partialThink,
            visibleResponse = prefix,
            isThinkingOpen = true
        )
    }
    val thought = raw.substring(openMatch.range.last + 1, closeMatch.range.first).trim()
    val after = raw.substring(closeMatch.range.last + 1).trimStart()
    val combinedVisible = listOf(prefix, after).filter { it.isNotEmpty() }.joinToString("\n\n")
    return ExtractedThinking(
        thinkingText = thought,
        visibleResponse = combinedVisible,
        isThinkingOpen = false
    )
}
