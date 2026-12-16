package com.kairo.agent.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KairoRemoteSecurityTest {
    @Test
    fun `session tokens authorize only before their expiry`() {
        var now = 1_000L
        val sessions = RemoteSessionManager(
            ttlMillis = 500L,
            currentTimeMillis = { now },
            tokenFactory = { "test-session-token" }
        )

        val session = sessions.issue("7391")

        assertEquals(1_500L, session.expiresAtEpochMs)
        assertTrue(sessions.isAuthorized("Bearer test-session-token", "7391"))
        assertFalse(sessions.isAuthorized("Bearer another-token", "7391"))
        now = 1_500L
        assertFalse(sessions.isAuthorized("Bearer test-session-token", "7391"))
    }

    @Test
    fun `clearing sessions revokes otherwise valid tokens`() {
        val sessions = RemoteSessionManager(tokenFactory = { "test-session-token" })
        sessions.issue("")

        sessions.clear()

        assertFalse(sessions.isAuthorized("Bearer test-session-token", ""))
    }

    @Test
    fun `changing the configured pin revokes existing sessions`() {
        val sessions = RemoteSessionManager(tokenFactory = { "test-session-token" })
        sessions.issue("7391")

        assertFalse(sessions.isAuthorized("Bearer test-session-token", "8426"))
    }

    @Test
    fun `pin comparison rejects altered credentials`() {
        assertTrue(constantTimePinMatches("7391", "7391"))
        assertFalse(constantTimePinMatches("7391", "7392"))
        assertFalse(constantTimePinMatches("7391", ""))
    }

    @Test
    fun `remote URLs always use HTTPS`() {
        assertEquals("https://192.168.1.20:8765", buildSecureLocalUrl("192.168.1.20", 8765))
    }
}
