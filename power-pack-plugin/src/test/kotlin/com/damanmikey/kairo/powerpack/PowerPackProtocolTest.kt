package com.damanmikey.kairo.powerpack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PowerPackProtocolTest {

    @Test
    fun `resolves all eight tool names case-insensitively and with plugin prefix`() {
        assertEquals(PowerPackTool.POWER_SHELL, PowerPackTool.resolve("power_shell"))
        assertEquals(PowerPackTool.POWER_PYTHON, PowerPackTool.resolve("PLUGIN_POWER_PYTHON"))
        assertEquals(PowerPackTool.POWER_BRIGHTNESS, PowerPackTool.resolve(" power_brightness "))
        assertEquals(PowerPackTool.POWER_UI_READ, PowerPackTool.resolve("power_ui_read"))
        assertEquals(PowerPackTool.POWER_UI_TAP, PowerPackTool.resolve("power_ui_tap"))
        assertEquals(PowerPackTool.POWER_UI_SWIPE, PowerPackTool.resolve("power_ui_swipe"))
        assertEquals(PowerPackTool.POWER_UI_GLOBAL, PowerPackTool.resolve("power_ui_global"))
        assertEquals(PowerPackTool.POWER_RELEASE_CHECK, PowerPackTool.resolve("plugin_power_release_check"))
        assertNull(PowerPackTool.resolve("unknown_tool"))
    }

    @Test
    fun `parses shell and python arguments including aliases and rejects blanks`() {
        val shell = PowerPackToolParser.parse("power_shell", """{"cmd":"uname -a","use_root":false}""").getOrThrow()
        assertEquals(ParsedToolCall.Shell("uname -a", preferRoot = false), shell)
        assertTrue(PowerPackToolParser.parse("power_shell", """{"command":"   "}""").isFailure)

        val py = PowerPackToolParser.parse("power_python", """{"code":"print(2+2)"}""").getOrThrow()
        assertEquals(ParsedToolCall.Python("print(2+2)"), py)
        assertTrue(PowerPackToolParser.parse("power_python", "{}").isFailure)
    }

    @Test
    fun `clamps brightness percentage and handles auto mode`() {
        val clampedLow = PowerPackToolParser.parse("power_brightness", """{"percent":0}""").getOrThrow()
        assertEquals(ParsedToolCall.Brightness(percent = 5, autoMode = false), clampedLow)

        val clampedHigh = PowerPackToolParser.parse("power_brightness", """{"level":"140%"}""").getOrThrow()
        assertEquals(ParsedToolCall.Brightness(percent = 100, autoMode = false), clampedHigh)

        val auto = PowerPackToolParser.parse("power_brightness", """{"mode":"auto"}""").getOrThrow()
        assertEquals(ParsedToolCall.Brightness(percent = null, autoMode = true), auto)

        assertTrue(PowerPackToolParser.parse("power_brightness", "{}").isFailure)
    }

    @Test
    fun `parses UI automation arguments and validates directions and actions`() {
        val read = PowerPackToolParser.parse("power_ui_read", "").getOrThrow()
        assertEquals(ParsedToolCall.UiRead(maxItems = 45), read)

        val tapByText = PowerPackToolParser.parse("power_ui_tap", """{"text":"Allow","x":0,"y":0}""").getOrThrow()
        assertEquals(ParsedToolCall.UiTap(text = "Allow", x = null, y = null), tapByText)

        val tapByCoords = PowerPackToolParser.parse("power_ui_tap", """{"x":320,"y":640}""").getOrThrow()
        assertEquals(ParsedToolCall.UiTap(text = null, x = 320f, y = 640f), tapByCoords)

        assertTrue(PowerPackToolParser.parse("power_ui_tap", """{"x":-1,"y":10}""").isFailure)

        val swipe = PowerPackToolParser.parse("power_ui_swipe", """{"direction":"UP"}""").getOrThrow()
        assertEquals(ParsedToolCall.UiSwipe("up"), swipe)
        assertTrue(PowerPackToolParser.parse("power_ui_swipe", """{"direction":"diagonal"}""").isFailure)

        val global = PowerPackToolParser.parse("power_ui_global", """{"action":"quicksettings"}""").getOrThrow()
        assertEquals(ParsedToolCall.UiGlobal("quick_settings"), global)
        assertTrue(PowerPackToolParser.parse("power_ui_global", """{"action":"reboot"}""").isFailure)
    }

    @Test
    fun `validates release check repository slug and rejects malformed JSON`() {
        val def = PowerPackToolParser.parse("power_release_check", "{}").getOrThrow()
        assertEquals(ParsedToolCall.ReleaseCheck("DaDevMikey/Kairo", includeNotes = true), def)

        assertTrue(
            PowerPackToolParser.parse("power_release_check", """{"repo":"https://evil.test/foo"}""").isFailure
        )
        assertTrue(PowerPackToolParser.parse("power_shell", """{"command":"ls""").isFailure)
    }

    @Test
    fun `enforces required scopes per tool`() {
        assertEquals(
            listOf(PowerPackProtocol.SCOPE_INTERNET),
            PowerPackToolParser.missingScopes(PowerPackTool.POWER_RELEASE_CHECK, listOf("read_device", "ui_actions"))
        )
        assertEquals(
            emptyList<String>(),
            PowerPackToolParser.missingScopes(PowerPackTool.POWER_SHELL, listOf(" UI_ACTIONS "))
        )
        assertEquals(
            listOf(PowerPackProtocol.SCOPE_READ_DEVICE),
            PowerPackToolParser.missingScopes(PowerPackTool.POWER_PYTHON, listOf("ui_actions"))
        )
    }

    @Test
    fun `SimpleJson parses escapes unicode and nested structures`() {
        val parsed = SimpleJson.parseObject(
            """{"msg":"Line1\nLine2 \"quoted\" \u0041","ok":true,"n":-42,"arr":[1,{"k":2.5}]}"""
        )
        assertEquals("Line1\nLine2 \"quoted\" A", parsed.string("msg"))
        assertEquals(true, parsed.boolean("ok"))
        assertEquals(-42, parsed.int("n"))
        assertFalse(parsed.isEmpty())
        assertEquals(2, parsed.array("arr").size)
    }

    @Test
    fun `manifest tools_json declares all eight PowerPackTool entries validly`() {
        val manifestFile = listOf(
            File("src/main/AndroidManifest.xml"),
            File("power-pack-plugin/src/main/AndroidManifest.xml")
        ).first { it.isFile }
        val xml = manifestFile.readText()
        val match = Regex("""android:name="kairo\.plugin\.tools_json"\s+android:value='([^']+)'""")
            .find(xml)
        assertTrue("Expected kairo.plugin.tools_json meta-data in AndroidManifest.xml", match != null)
        // AAPT2 unescapes one backslash layer in XML attribute values at compile time.
        val rawJson = match!!.groupValues[1].replace("\\\\", "\\")
        val items = SimpleJson.parseArray(rawJson)
        val declaredNames = items.mapNotNull { (it as? JsonObjectMap)?.string("name") }
        assertEquals(PowerPackTool.entries.map { it.wireName }, declaredNames)
        items.forEach { item ->
            val obj = item as JsonObjectMap
            assertFalse(obj.string("desc").isNullOrBlank())
            val argsHint = obj.string("args").orEmpty()
            assertFalse(argsHint.isBlank())
            SimpleJson.parseObject(argsHint)
        }
        assertEquals(1001, PowerPackProtocol.MSG_EXECUTE_TOOL)
        assertEquals(1002, PowerPackProtocol.MSG_TOOL_RESULT)
        assertEquals("tool", PowerPackProtocol.EXTRA_TOOL_NAME)
        assertEquals("args_json", PowerPackProtocol.EXTRA_ARGS_JSON)
        assertEquals("granted_scopes", PowerPackProtocol.EXTRA_GRANTED_SCOPES)
        assertEquals("success", PowerPackProtocol.EXTRA_RESULT_SUCCESS)
        assertEquals("summary", PowerPackProtocol.EXTRA_RESULT_SUMMARY)
        assertEquals("output", PowerPackProtocol.EXTRA_RESULT_OUTPUT)
    }
}
