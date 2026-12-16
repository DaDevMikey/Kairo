package com.kairo.agent.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenContextHolderTest {

    @Test
    fun `new session replaces prior context and rejects late completion`() {
        ScreenContextHolder.beginSession("prior")
        assertNull(ScreenContextHolder.snapshot("prior"))
        assertTrue(ScreenContextHolder.completeSession("prior", null, "sensitive prior text"))

        ScreenContextHolder.beginSession("current")
        assertNull(ScreenContextHolder.snapshot("prior"))
        assertFalse(ScreenContextHolder.completeSession("prior", null, "late prior text"))
        assertTrue(ScreenContextHolder.completeSession("current", null, null))

        val current = ScreenContextHolder.snapshot("current")
        assertEquals("current", current?.sessionId)
        assertNull(current?.screenText)
        ScreenContextHolder.discardSession("current")
    }

    @Test
    fun `matching session preserves current context until consumption`() {
        ScreenContextHolder.beginSession("current")
        assertTrue(ScreenContextHolder.completeSession("current", null, "current screen text"))

        assertEquals("current screen text", ScreenContextHolder.snapshot("current")?.screenText)
        assertEquals("current screen text", ScreenContextHolder.consumeSession("current")?.screenText)
        assertNull(ScreenContextHolder.snapshot("current"))
    }
}
