package com.kairo.agent.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class CustomMacro(
    val id: String = UUID.randomUUID().toString(),
    val trigger: String,
    val title: String,
    val promptTemplate: String
)

internal fun normalizeMacroTrigger(raw: String): String {
    val cleaned = raw.trim()
        .removePrefix("/")
        .removePrefix("@")
        .lowercase()
        .replace(Regex("""[^a-z0-9_]+"""), "_")
        .trim('_')
    return cleaned.take(28).ifBlank { "macro" }
}

/**
 * Local JSON store for user-defined custom slash macros (`/macro`) kept privately on-device.
 */
class MacroStore(context: Context) {
    private val macrosFile = File(context.applicationContext.filesDir, "custom_macros.json")

    fun loadMacros(): List<CustomMacro> {
        if (!macrosFile.exists()) return defaultMacros()
        return runCatching {
            val array = JSONArray(macrosFile.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val trigger = normalizeMacroTrigger(obj.optString("trigger"))
                    val title = obj.optString("title").trim().ifBlank { trigger }
                    val template = obj.optString("promptTemplate").trim()
                    if (template.isNotEmpty()) {
                        add(
                            CustomMacro(
                                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                trigger = trigger,
                                title = title,
                                promptTemplate = template
                            )
                        )
                    }
                }
            }
        }.getOrElse { emptyList() }
    }

    fun upsertMacro(macro: CustomMacro): List<CustomMacro> = synchronized(fileLock) {
        val clean = macro.copy(
            trigger = normalizeMacroTrigger(macro.trigger),
            title = macro.title.trim().ifBlank { normalizeMacroTrigger(macro.trigger) },
            promptTemplate = macro.promptTemplate.trim()
        )
        if (clean.promptTemplate.isEmpty()) return@synchronized loadMacros()
        val current = loadMacros().filterNot { it.id == clean.id || it.trigger == clean.trigger }
        val updated = (listOf(clean) + current).take(MAX_MACROS)
        writeMacros(updated)
        updated
    }

    fun deleteMacro(id: String): List<CustomMacro> = synchronized(fileLock) {
        val updated = loadMacros().filterNot { it.id == id }
        writeMacros(updated)
        updated
    }

    private fun writeMacros(macros: List<CustomMacro>) {
        val arr = JSONArray()
        macros.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("trigger", m.trigger)
                    put("title", m.title)
                    put("promptTemplate", m.promptTemplate)
                }
            )
        }
        runCatching {
            val tmp = File(macrosFile.parentFile, "${macrosFile.name}.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(macrosFile)) {
                tmp.copyTo(macrosFile, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun defaultMacros(): List<CustomMacro> = listOf(
        CustomMacro(
            id = "preset_morning",
            trigger = "morning",
            title = "Morning Brief",
            promptTemplate = "Give me a crisp morning briefing: check current weather, unread notifications, and today's Health summary."
        ),
        CustomMacro(
            id = "preset_summarize_clip",
            trigger = "clip",
            title = "Summarize Clipboard",
            promptTemplate = "Search my recent clipboard ephemeral memory and summarize the latest item in 3 concise bullets."
        )
    )

    private companion object {
        const val MAX_MACROS = 24
        val fileLock = Any()
    }
}
