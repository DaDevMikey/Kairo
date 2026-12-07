package com.kairo.agent.data

import com.kairo.agent.ui.main.ConversationTurn

enum class ExportFormat(val extension: String, val mimeType: String) {
    MARKDOWN("md", "text/markdown"),
    JSON("json", "application/json")
}

/**
 * Pure-Kotlin formatters for exporting chats and saved memories locally via Android SAF.
 */
object ChatExportFormatter {

    fun formatConversationAsMarkdown(title: String, turns: List<ConversationTurn>): String = buildString {
        appendLine("# ${title.ifBlank { "Kairo Conversation" }}")
        appendLine()
        turns.forEachIndexed { idx, turn ->
            appendLine("## Turn ${idx + 1}")
            appendLine("**You:**")
            appendLine(turn.prompt)
            appendLine()
            if (!turn.actionSummary.isNullOrBlank()) {
                appendLine("> Action: ${turn.actionSummary}")
                appendLine()
            }
            appendLine("**Kairo:**")
            appendLine(turn.response)
            appendLine()
        }
    }.trimEnd()

    fun formatConversationAsJson(title: String, turns: List<ConversationTurn>): String = buildString {
        appendLine("{")
        appendLine("  \"title\": \"${escapeJson(title.ifBlank { "Kairo Conversation" })}\",")
        appendLine("  \"turns\": [")
        turns.forEachIndexed { idx, t ->
            val comma = if (idx < turns.lastIndex) "," else ""
            appendLine("    {")
            appendLine("      \"prompt\": \"${escapeJson(t.prompt)}\",")
            appendLine("      \"response\": \"${escapeJson(t.response)}\",")
            appendLine("      \"actionSummary\": ${if (t.actionSummary != null) "\"${escapeJson(t.actionSummary)}\"" else "null"}")
            appendLine("    }$comma")
        }
        appendLine("  ]")
        append("}")
    }

    fun formatSavedRecord(record: ChatRecord, format: ExportFormat): String {
        val turns = record.turns.ifEmpty {
            listOf(SavedTurn(record.prompt, record.response, record.actionSummary))
        }.map {
            ConversationTurn(
                prompt = it.prompt,
                response = it.response,
                actionSummary = it.actionSummary
            )
        }
        return when (format) {
            ExportFormat.MARKDOWN -> formatConversationAsMarkdown(record.prompt.take(64), turns)
            ExportFormat.JSON -> formatConversationAsJson(record.prompt.take(64), turns)
        }
    }

    fun formatMemories(memories: List<MemoryItem>, format: ExportFormat): String = when (format) {
        ExportFormat.MARKDOWN -> buildString {
            appendLine("# Kairo Local Memories")
            appendLine()
            memories.forEach { m ->
                appendLine("- ${m.fact}")
            }
        }.trimEnd()

        ExportFormat.JSON -> buildString {
            appendLine("{")
            appendLine("  \"memories\": [")
            memories.forEachIndexed { idx, m ->
                val comma = if (idx < memories.lastIndex) "," else ""
                appendLine("    {\"id\": \"${escapeJson(m.id)}\", \"fact\": \"${escapeJson(m.fact)}\"}$comma")
            }
            appendLine("  ]")
            append("}")
        }
    }

    private fun escapeJson(raw: String): String = buildString(raw.length + 16) {
        raw.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }
}
