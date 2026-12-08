package com.kairo.agent.ui.components

import com.kairo.agent.data.AgentSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThinkingExtractorTest {

    @Test
    fun `extracts closed think block and trims visible response`() {
        val raw = "<think>Check device battery first.\nThen format answer.</think>\nBattery is at 84%."
        val extracted = extractThinkingFromResponse(raw)
        assertEquals("Check device battery first.\nThen format answer.", extracted.thinkingText)
        assertEquals("Battery is at 84%.", extracted.visibleResponse)
        assertFalse(extracted.isThinkingOpen)
    }

    @Test
    fun `extracts closed thought block case insensitively`() {
        val raw = "<THOUGHT>Reasoning step</THOUGHT>Final reply"
        val extracted = extractThinkingFromResponse(raw)
        assertEquals("Reasoning step", extracted.thinkingText)
        assertEquals("Final reply", extracted.visibleResponse)
        assertFalse(extracted.isThinkingOpen)
    }

    @Test
    fun `handles streaming unclosed think block`() {
        val raw = "<think>Working on step 1..."
        val extracted = extractThinkingFromResponse(raw)
        assertEquals("Working on step 1...", extracted.thinkingText)
        assertEquals("", extracted.visibleResponse)
        assertTrue(extracted.isThinkingOpen)
    }

    @Test
    fun `passes through plain response unchanged`() {
        val raw = "Hello! How can I help?"
        val extracted = extractThinkingFromResponse(raw)
        assertEquals("", extracted.thinkingText)
        assertEquals(raw, extracted.visibleResponse)
        assertFalse(extracted.isThinkingOpen)
    }

    @Test
    fun `agent settings defaults showDebugShortcut to false and supports toggling`() {
        val defaults = AgentSettings()
        assertFalse(defaults.showDebugShortcut)
        val enabled = defaults.copy(showDebugShortcut = true)
        assertTrue(enabled.showDebugShortcut)
    }
}
