package com.damanmikey.kairo.powerpack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallerVerifierTest {

    @Test
    fun `allows com_kairo_agent and com_kairo_agent_lite`() {
        val full = CallerVerifier.verifyUid(10240) { arrayOf("com.kairo.agent") }
        assertEquals(CallerCheckResult.Allowed("com.kairo.agent"), full)

        val lite = CallerVerifier.verifyUid(10241) { arrayOf("com.kairo.agent.lite") }
        assertEquals(CallerCheckResult.Allowed("com.kairo.agent.lite"), lite)

        val play = CallerVerifier.verifyUid(10242) { arrayOf("com.kairo.agent.play") }
        assertEquals(CallerCheckResult.Allowed("com.kairo.agent.play"), play)
    }

    @Test
    fun `rejects invalid uids rogue packages and empty lookup results`() {
        assertTrue(CallerVerifier.verifyUid(-1) { arrayOf("com.kairo.agent") } is CallerCheckResult.Denied)
        assertTrue(CallerVerifier.verifyUid(0) { arrayOf("android") } is CallerCheckResult.Denied)
        assertTrue(CallerVerifier.verifyUid(10300) { arrayOf("com.evil.caller") } is CallerCheckResult.Denied)
        assertTrue(CallerVerifier.verifyUid(10301) { emptyArray() } is CallerCheckResult.Denied)
        assertTrue(CallerVerifier.verifyUid(10302) { null } is CallerCheckResult.Denied)
    }
}
