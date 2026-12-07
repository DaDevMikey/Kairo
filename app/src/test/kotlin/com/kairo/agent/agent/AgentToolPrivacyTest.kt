package com.kairo.agent.agent

import com.kairo.agent.ui.components.ExternalAccessKind
import com.kairo.agent.ui.components.addSuppressedWarningKey
import com.kairo.agent.ui.components.extractDisplayHost
import com.kairo.agent.ui.components.isWarningKeySuppressed
import com.kairo.agent.ui.components.toolConfirmationWarningKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentToolPrivacyTest {

    @Test
    fun `internet tools require explicit internet confirmation`() {
        assertEquals(ToolConfirmationKind.INTERNET_CONNECTION, classifyToolConfirmation("web_search"))
        assertEquals(ToolConfirmationKind.INTERNET_CONNECTION, classifyToolConfirmation("get_weather"))
    }

    @Test
    fun `remote MCP requires internet confirmation while loopback stays local`() {
        val localServer = "http://127.0.0.1:3000/mcp"
        val localhostServer = "http://localhost:8080/mcp"
        val remoteServer = "https://tools.example.com/mcp"

        assertTrue(isLoopbackServerUrl(localServer))
        assertTrue(isLoopbackServerUrl(localhostServer))
        assertFalse(isLoopbackServerUrl(remoteServer))

        assertNull(classifyToolConfirmation("call_mcp_tool", localServer))
        assertNull(classifyToolConfirmation("call_mcp_tool", localhostServer))
        assertEquals(ToolConfirmationKind.INTERNET_CONNECTION, classifyToolConfirmation("call_mcp_tool", remoteServer))
    }

    @Test
    fun `external app and browser launchers require confirmation while translate stays local`() {
        assertEquals(ToolConfirmationKind.EXTERNAL_APP, classifyToolConfirmation("open_url"))
        assertEquals(ToolConfirmationKind.EXTERNAL_APP, classifyToolConfirmation("search_youtube"))
        assertNull(classifyToolConfirmation("translate_text"))
        assertNull(classifyToolConfirmation("get_device_status"))
        assertNull(classifyToolConfirmation("run_python_script"))
    }

    @Test
    fun `extractDisplayHost isolates hostnames cleanly for warnings`() {
        assertEquals("api.github.com", extractDisplayHost("https://api.github.com/repos/DaDevMikey/Kairo/releases"))
        assertEquals("kairo.mikeyslabs.xyz", extractDisplayHost("https://kairo.mikeyslabs.xyz/privacy.html"))
        assertEquals("127.0.0.1", extractDisplayHost("http://127.0.0.1:3000/mcp"))
    }

    @Test
    fun `warning suppression tracks per-category opt-outs while keeping device actions guarded`() {
        assertNull(toolConfirmationWarningKey(ToolConfirmationKind.DEVICE_ACTION))
        val internetKey = toolConfirmationWarningKey(ToolConfirmationKind.INTERNET_CONNECTION)!!
        val appKey = toolConfirmationWarningKey(ToolConfirmationKind.EXTERNAL_APP)!!

        val updated = addSuppressedWarningKey(emptySet(), ExternalAccessKind.UPDATE_CHECK.name)
        val withTools = addSuppressedWarningKey(updated, internetKey)

        assertTrue(isWarningKeySuppressed(withTools, ExternalAccessKind.UPDATE_CHECK.name))
        assertTrue(isWarningKeySuppressed(withTools, internetKey))
        assertFalse(isWarningKeySuppressed(withTools, ExternalAccessKind.EXTERNAL_LINK.name))
        assertFalse(isWarningKeySuppressed(withTools, appKey))
    }
}
