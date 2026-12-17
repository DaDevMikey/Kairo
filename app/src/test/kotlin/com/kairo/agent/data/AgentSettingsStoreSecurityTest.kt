package com.kairo.agent.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentSettingsStoreSecurityTest {
    @Test
    fun staleSettingsCannotReplacePersistedCredential() {
        val staleSettings = AgentSettings(remoteControlPin = "stale-credential")
        val rotatedCredential = "R".repeat(REMOTE_CONTROL_CREDENTIAL_MIN_LENGTH)

        val mergedSettings = staleSettings.withPersistedRemoteControlCredential(rotatedCredential)

        assertEquals(rotatedCredential, mergedSettings.remoteControlPin)
    }

    @Test
    fun credentialPolicyRejectsLegacyPins() {
        assertFalse(isUsableRemoteControlCredential(""))
        assertFalse(isUsableRemoteControlCredential("123456789012"))
        assertFalse(isUsableRemoteControlCredential("A".repeat(31) + " "))
        assertTrue(isUsableRemoteControlCredential("A".repeat(REMOTE_CONTROL_CREDENTIAL_MIN_LENGTH)))
    }
}
