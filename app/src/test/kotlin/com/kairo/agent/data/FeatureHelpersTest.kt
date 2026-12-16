package com.kairo.agent.data

import com.kairo.agent.ui.components.isCompactCoverDimensions
import com.kairo.agent.ui.main.ConversationTurn
import com.kairo.agent.update.UpdateChecker
import com.kairo.agent.update.buildOfficialPluginUpdateInfo
import com.kairo.agent.update.isNewerSemver
import com.kairo.agent.update.isOfficialKairoUpdateUrl
import com.kairo.agent.update.isOfficialPluginPackage
import com.kairo.agent.update.resolvePluginUpdateEndpoint
import com.kairo.agent.update.shouldRunBackgroundPluginCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Random
import java.util.zip.Deflater

class FeatureHelpersTest {

    @Test
    fun `chat export formatter produces valid markdown and escaped json`() {
        val turns = listOf(
            ConversationTurn(
                prompt = "Summarize \"notes\"\nLine 2",
                response = "Done!",
                actionSummary = "Saved note"
            )
        )

        val md = ChatExportFormatter.formatConversationAsMarkdown("Daily Brief", turns)
        assertTrue(md.contains("# Daily Brief"))
        assertTrue(md.contains("## Turn 1"))
        assertTrue(md.contains("> Action: Saved note"))
        assertTrue(md.contains("Done!"))

        val json = ChatExportFormatter.formatConversationAsJson("Quote \"Test\"", turns)
        assertTrue(json.contains("\"title\": \"Quote \\\"Test\\\"\""))
        assertTrue(json.contains("\"prompt\": \"Summarize \\\"notes\\\"\\nLine 2\""))
        assertTrue(json.contains("\"actionSummary\": \"Saved note\""))
    }

    @Test
    fun `chat export formatter exports memories and multi-turn saved records`() {
        val memories = listOf(
            MemoryItem(id = "m1", fact = "Lives in Amsterdam"),
            MemoryItem(id = "m2", fact = "Prefers \"concise\" answers")
        )
        val md = ChatExportFormatter.formatMemories(memories, ExportFormat.MARKDOWN)
        assertTrue(md.contains("- Lives in Amsterdam"))

        val json = ChatExportFormatter.formatMemories(memories, ExportFormat.JSON)
        assertTrue(json.contains("\"id\": \"m1\""))
        assertTrue(json.contains("\\\"concise\\\""))

        val saved = ChatRecord(
            id = "c1",
            prompt = "First",
            response = "Resp 1",
            turns = listOf(
                SavedTurn("First", "Resp 1"),
                SavedTurn("Second", "Resp 2")
            )
        )
        val savedMd = ChatExportFormatter.formatSavedRecord(saved, ExportFormat.MARKDOWN)
        assertTrue(savedMd.contains("## Turn 1"))
        assertTrue(savedMd.contains("## Turn 2"))
        assertTrue(savedMd.contains("Resp 2"))
    }

    @Test
    fun `normalizeMacroTrigger sanitizes slashes punctuation and length`() {
        assertEquals("morning", normalizeMacroTrigger("/Morning!"))
        assertEquals("daily_notes", normalizeMacroTrigger("  @Daily Notes!! "))
        assertEquals("macro", normalizeMacroTrigger("///"))
        assertTrue(normalizeMacroTrigger("/a_very_long_custom_macro_trigger_name_here").length <= 28)
    }

    @Test
    fun `local document extractor reads plain and FlateDecode pdf text streams`() {
        val streamContent = "BT (Hello Kairo PDF) Tj [(Nested ) 10 (Array)] TJ ET"
        val syntheticPdf = pdfWithFlateStreams(streamContent.toByteArray(Charsets.ISO_8859_1))

        val text = LocalDocumentExtractor.extractPdfText(syntheticPdf)
        assertTrue(text.contains("Hello Kairo PDF"))
        assertTrue(text.contains("Nested Array"))
    }

    @Test
    fun `local document extractor stops after excessive Flate expansion`() {
        val highExpansionStream = ByteArray(50_000) { 'A'.code.toByte() }
        val laterTextStream = "BT (Must Not Be Inflated) Tj ET".toByteArray(Charsets.ISO_8859_1)
        val syntheticPdf = pdfWithFlateStreams(highExpansionStream, laterTextStream)

        val text = LocalDocumentExtractor.extractPdfText(syntheticPdf)

        assertFalse(text.contains("Must Not Be Inflated"))
    }

    @Test
    fun `local document extractor enforces aggregate Flate output limit`() {
        val firstStream = moderatelyCompressiblePdfStream("First bounded stream")
        val secondStream = moderatelyCompressiblePdfStream("Second bounded stream")
        val overBudgetStream = moderatelyCompressiblePdfStream("Over aggregate limit")
        val syntheticPdf = pdfWithFlateStreams(firstStream, secondStream, overBudgetStream)

        val text = LocalDocumentExtractor.extractPdfText(syntheticPdf)

        assertTrue(text.contains("First bounded stream"))
        assertTrue(text.contains("Second bounded stream"))
        assertFalse(text.contains("Over aggregate limit"))
    }

    @Test
    fun `plugin scope and tool name normalization handle mixed metadata cleanly`() {
        val scopes = parsePluginScopes("read_device, internet; FILES unknown_scope")
        assertEquals(
            setOf(PluginScope.READ_DEVICE, PluginScope.INTERNET, PluginScope.FILES),
            scopes
        )
        assertEquals("calendar_sync_v2", normalizePluginToolName(" Calendar-Sync v2! "))

        val fallback = parsePluginToolsJson(
            toolsJson = null,
            legacyToolName = "My Tool!",
            legacyToolDesc = "Runs custom logic"
        )
        assertEquals(1, fallback.size)
        assertEquals("my_tool", fallback.first().name)
        assertEquals("Runs custom logic", fallback.first().description)
    }

    @Test
    fun `cover display and semver helpers classify dimensions and versions accurately`() {
        assertTrue(isCompactCoverDimensions(screenWidthDp = 320, screenHeightDp = 420))
        assertTrue(isCompactCoverDimensions(screenWidthDp = 412, screenHeightDp = 500))
        assertFalse(isCompactCoverDimensions(screenWidthDp = 412, screenHeightDp = 915))

        assertTrue(isNewerSemver("v1.6.0", "1.5.0"))
        assertTrue(isNewerSemver("1.5.1", "1.5.0"))
        assertFalse(isNewerSemver("1.5.0", "1.5.0"))
        assertFalse(isNewerSemver("1.4.9", "1.5.0"))
        assertTrue(isNewerSemver("v2.0.0-rc1", "1.9.9"))
    }

    @Test
    fun `plugin config activity, endpoint resolution, and background check schedule work cleanly`() {
        assertEquals(
            "com.damanmikey.kairo.powerpack.PowerPackActivity",
            resolvePluginActivityClassName("com.damanmikey.kairo.powerpack", ".PowerPackActivity")
        )
        assertEquals(
            "com.damanmikey.kairo.powerpack.PowerPackActivity",
            resolvePluginActivityClassName("com.damanmikey.kairo.powerpack", "com.damanmikey.kairo.powerpack.PowerPackActivity")
        )
        assertEquals(
            "com.damanmikey.kairo.powerpack.PowerPackActivity",
            resolvePluginActivityClassName("com.damanmikey.kairo.powerpack", "PowerPackActivity")
        )
        assertEquals(null, resolvePluginActivityClassName("com.damanmikey.kairo.powerpack", "  "))

        assertTrue(isOfficialPluginPackage("com.damanmikey.kairo.powerpack"))
        assertTrue(isOfficialKairoUpdateUrl(UpdateChecker.LATEST_RELEASE_API))
        assertEquals(
            "https://api.github.com/repos/example/my-plugin/releases/latest",
            resolvePluginUpdateEndpoint("https://github.com/example/my-plugin/releases/latest")
        )

        val now = 1_000_000_000L
        assertFalse(shouldRunBackgroundPluginCheck(autoCheckEnabled = false, hasPlugins = true, lastCheckMs = 0L, nowMs = now, minIntervalMs = 60_000L))
        assertFalse(shouldRunBackgroundPluginCheck(autoCheckEnabled = true, hasPlugins = false, lastCheckMs = 0L, nowMs = now, minIntervalMs = 60_000L))
        assertTrue(shouldRunBackgroundPluginCheck(autoCheckEnabled = true, hasPlugins = true, lastCheckMs = 0L, nowMs = now, minIntervalMs = 60_000L))
        assertFalse(shouldRunBackgroundPluginCheck(autoCheckEnabled = true, hasPlugins = true, lastCheckMs = now - 10_000L, nowMs = now, minIntervalMs = 60_000L))
        assertTrue(shouldRunBackgroundPluginCheck(autoCheckEnabled = true, hasPlugins = true, lastCheckMs = now - 60_000L, nowMs = now, minIntervalMs = 60_000L))
    }

    @Test
    fun `buildOfficialPluginUpdateInfo checks Power Pack version and honors Play includeApkUrl gate`() {
        val powerPack = KairoPlugin(
            packageName = "com.damanmikey.kairo.powerpack",
            name = "Kairo Power Pack",
            description = "Power tools",
            type = "addon",
            versionName = "1.0.0",
            updateUrl = UpdateChecker.LATEST_RELEASE_API
        )
        val assets = listOf(
            "Kairo-Power-Pack-Plugin.apk" to "https://github.com/DaDevMikey/Kairo/releases/download/v1.6.1/Kairo-Power-Pack-Plugin.apk"
        )
        assertEquals(
            null,
            buildOfficialPluginUpdateInfo(
                plugin = powerPack,
                body = "Kairo v1.6.0 release notes without plugin version line",
                htmlUrl = "https://github.com/DaDevMikey/Kairo/releases/tag/v1.6.0",
                apkAssets = assets,
                includeApkUrl = true
            )
        )

        val githubUpdate = buildOfficialPluginUpdateInfo(
            plugin = powerPack,
            body = "- Kairo Power Pack (`v1.1.0`) — Kairo-Power-Pack-Plugin.apk",
            htmlUrl = "https://github.com/DaDevMikey/Kairo/releases/tag/v1.6.1",
            apkAssets = assets,
            includeApkUrl = true
        )
        assertEquals("1.1.0", githubUpdate?.latestVersion)
        assertEquals(
            "https://github.com/DaDevMikey/Kairo/releases/download/v1.6.1/Kairo-Power-Pack-Plugin.apk",
            githubUpdate?.apkUrl
        )

        val playUpdate = buildOfficialPluginUpdateInfo(
            plugin = powerPack,
            body = "- Kairo Power Pack (`v1.1.0`) — Kairo-Power-Pack-Plugin.apk",
            htmlUrl = "https://github.com/DaDevMikey/Kairo/releases/tag/v1.6.1",
            apkAssets = assets,
            includeApkUrl = false
        )
        assertEquals("1.1.0", playUpdate?.latestVersion)
        assertEquals(null, playUpdate?.apkUrl)
        assertEquals("https://github.com/DaDevMikey/Kairo/releases/tag/v1.6.1", playUpdate?.releaseUrl)
    }

    private fun pdfWithFlateStreams(vararg streams: ByteArray): ByteArray = ByteArrayOutputStream().apply {
        write("%PDF-1.4\n".toByteArray(Charsets.ISO_8859_1))
        streams.forEachIndexed { index, stream ->
            val compressed = deflate(stream)
            write("${index + 1} 0 obj\n<< /Length ${compressed.size} /Filter /FlateDecode >>\nstream\n".toByteArray(Charsets.ISO_8859_1))
            write(compressed)
            write("\nendstream\nendobj\n".toByteArray(Charsets.ISO_8859_1))
        }
        write("%%EOF".toByteArray(Charsets.ISO_8859_1))
    }.toByteArray()

    private fun deflate(source: ByteArray): ByteArray {
        val deflater = Deflater()
        return try {
            deflater.setInput(source)
            deflater.finish()
            ByteArrayOutputStream().use { out ->
                val buffer = ByteArray(4 * 1024)
                while (!deflater.finished()) {
                    val count = deflater.deflate(buffer)
                    out.write(buffer, 0, count)
                }
                out.toByteArray()
            }
        } finally {
            deflater.end()
        }
    }

    private fun moderatelyCompressiblePdfStream(marker: String): ByteArray {
        val repeatingBlock = ByteArray(16 * 1024).also { Random(7L).nextBytes(it) }
        val stream = ByteArray(750_000) { repeatingBlock[it % repeatingBlock.size] }
        val markerBytes = "BT ($marker) Tj ET".toByteArray(Charsets.ISO_8859_1)
        markerBytes.copyInto(stream, destinationOffset = stream.size - markerBytes.size)
        return stream
    }
}
