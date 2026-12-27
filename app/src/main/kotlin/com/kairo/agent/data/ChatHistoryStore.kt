package com.kairo.agent.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class SavedTurn(
    val prompt: String,
    val response: String,
    val actionSummary: String? = null,
    val versions: List<String> = emptyList(),
    val selectedVersionIndex: Int = 0
)

data class ChatRecord(
    val id: String,
    val prompt: String,
    val response: String,
    val actionSummary: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
    val turns: List<SavedTurn> = emptyList()
)

/**
 * Persists recent Kairo conversations (multi-turn sessions + alternative response versions)
 * to app-private storage as JSON.
 */
class ChatHistoryStore(context: Context) {

    private val historyFile = File(context.applicationContext.filesDir, "recent_chats.json")

    fun loadChats(): List<ChatRecord> {
        if (!historyFile.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(historyFile.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val turnsArray = obj.optJSONArray("turns")
                    val parsedTurns = if (turnsArray != null) {
                        buildList {
                            for (j in 0 until turnsArray.length()) {
                                val t = turnsArray.getJSONObject(j)
                                val resp = t.optString("response")
                                val verArr = t.optJSONArray("versions")
                                val versions = if (verArr != null && verArr.length() > 0) {
                                    buildList {
                                        for (v in 0 until verArr.length()) {
                                            val item = verArr.optString(v)
                                            if (item.isNotEmpty()) add(item)
                                        }
                                    }
                                } else {
                                    if (resp.isNotEmpty()) listOf(resp) else emptyList()
                                }
                                val selIdx = t.optInt("selectedVersionIndex", 0)
                                    .coerceIn(0, (versions.size - 1).coerceAtLeast(0))
                                add(
                                    SavedTurn(
                                        prompt = t.optString("prompt"),
                                        response = versions.getOrElse(selIdx) { resp },
                                        actionSummary = t.optString("actionSummary").takeIf { it.isNotBlank() },
                                        versions = versions,
                                        selectedVersionIndex = selIdx
                                    )
                                )
                            }
                        }
                    } else {
                        emptyList()
                    }
                    val p = obj.optString("prompt")
                    val r = obj.optString("response")
                    val a = obj.optString("actionSummary").takeIf { it.isNotBlank() }
                    add(
                        ChatRecord(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            prompt = p,
                            response = r,
                            actionSummary = a,
                            timestampMs = obj.optLong("timestampMs", 0L),
                            turns = parsedTurns.ifEmpty {
                                if (p.isNotBlank() || r.isNotBlank()) {
                                    listOf(SavedTurn(p, r, a, versions = if (r.isNotEmpty()) listOf(r) else emptyList()))
                                } else {
                                    emptyList()
                                }
                            }
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    fun saveSessionTurns(turns: List<SavedTurn>, sessionId: String) = synchronized(fileLock) {
        val cleanTurns = turns.filter { it.prompt.isNotBlank() || it.response.isNotBlank() }
        if (cleanTurns.isEmpty()) return@synchronized
        val first = cleanTurns.first()
        val existingChats = loadChats()
        val updatedRecord = ChatRecord(
            id = sessionId,
            prompt = first.prompt,
            response = first.response,
            actionSummary = first.actionSummary,
            timestampMs = System.currentTimeMillis(),
            turns = cleanTurns
        )
        val updated = buildList {
            add(updatedRecord)
            addAll(existingChats.filterNot { it.id == sessionId })
        }.take(MAX_CHATS)
        writeChats(updated)
    }

    fun saveChat(prompt: String, response: String, actionSummary: String?, sessionId: String? = null) = synchronized(fileLock) {
        val trimmedPrompt = prompt.trim()
        val trimmedResponse = response.trim()
        if (trimmedPrompt.isEmpty() && trimmedResponse.isEmpty()) return@synchronized

        val newTurn = SavedTurn(
            prompt = trimmedPrompt,
            response = trimmedResponse,
            actionSummary = actionSummary?.takeIf { it.isNotBlank() },
            versions = if (trimmedResponse.isNotEmpty()) listOf(trimmedResponse) else emptyList(),
            selectedVersionIndex = 0
        )
        val existingChats = loadChats()
        val existingMatch = if (!sessionId.isNullOrBlank()) existingChats.firstOrNull { it.id == sessionId } else null

        val updatedRecord = if (existingMatch != null) {
            existingMatch.copy(
                turns = existingMatch.turns + newTurn,
                timestampMs = System.currentTimeMillis()
            )
        } else {
            ChatRecord(
                id = sessionId ?: UUID.randomUUID().toString(),
                prompt = trimmedPrompt,
                response = trimmedResponse,
                actionSummary = newTurn.actionSummary,
                timestampMs = System.currentTimeMillis(),
                turns = listOf(newTurn)
            )
        }

        val updated = buildList {
            add(updatedRecord)
            addAll(existingChats.filterNot { it.id == updatedRecord.id })
        }.take(MAX_CHATS)

        writeChats(updated)
    }

    fun deleteChat(id: String) = synchronized(fileLock) {
        val updated = loadChats().filterNot { it.id == id }
        writeChats(updated)
    }

    fun clearChats() = synchronized(fileLock) {
        runCatching {
            if (historyFile.exists()) historyFile.delete()
        }
    }

    private fun writeChats(chats: List<ChatRecord>) {
        val array = JSONArray()
        chats.forEach { chat ->
            array.put(
                JSONObject().apply {
                    put("id", chat.id)
                    put("prompt", chat.prompt)
                    put("response", chat.response)
                    put("actionSummary", chat.actionSummary.orEmpty())
                    put("timestampMs", chat.timestampMs)
                    val turnsArr = JSONArray()
                    chat.turns.forEach { t ->
                        turnsArr.put(
                            JSONObject().apply {
                                put("prompt", t.prompt)
                                put("response", t.response)
                                put("actionSummary", t.actionSummary.orEmpty())
                                val verArr = JSONArray()
                                t.versions.forEach { v -> verArr.put(v) }
                                put("versions", verArr)
                                put("selectedVersionIndex", t.selectedVersionIndex)
                            }
                        )
                    }
                    put("turns", turnsArr)
                }
            )
        }
        runCatching {
            val tmp = File(historyFile.parentFile, "${historyFile.name}.tmp")
            tmp.writeText(array.toString())
            if (!tmp.renameTo(historyFile)) {
                tmp.copyTo(historyFile, overwrite = true)
                tmp.delete()
            }
        }
    }

    private companion object {
        const val MAX_CHATS = 30
        val fileLock = Any()
    }
}
