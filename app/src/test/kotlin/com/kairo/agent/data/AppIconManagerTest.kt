package com.kairo.agent.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AppIconManagerTest {

    @Test
    fun `sinterklaas activates Nov 15 to Dec 5 only when Dutch`() {
        assertEquals(
            AppIconMode.SINTERKLAAS,
            AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 11, 15, "nl", "en")
        )
        assertEquals(
            AppIconMode.SINTERKLAAS,
            AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 12, 5, "en", "nl")
        )
        assertEquals(
            AppIconMode.DEFAULT,
            AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 11, 20, "en", "en")
        )
    }

    @Test
    fun `christmas activates Dec 15 to Dec 26`() {
        assertEquals(
            AppIconMode.CHRISTMAS,
            AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 12, 15, "en", "en")
        )
        assertEquals(
            AppIconMode.CHRISTMAS,
            AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 12, 26, "nl", "nl")
        )
        assertEquals(
            AppIconMode.DEFAULT,
            AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 12, 14, "en", "en")
        )
    }

    @Test
    fun `new year activates Dec 31 and Jan 1`() {
        assertEquals(
            AppIconMode.NEW_YEAR,
            AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 12, 31, "en", "en")
        )
        assertEquals(
            AppIconMode.NEW_YEAR,
            AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 1, 1, "en", "en")
        )
    }

    @Test
    fun `halloween activates Oct 31`() {
        assertEquals(
            AppIconMode.HALLOWEEN,
            AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 10, 31, "en", "en")
        )
    }

    @Test
    fun `manual override bypasses seasonal auto logic`() {
        assertEquals(
            AppIconMode.DUTCH_FLAG,
            AppIconManager.resolveEffectiveVariant(AppIconMode.DUTCH_FLAG, 12, 25, "en", "en")
        )
        assertEquals(
            AppIconMode.MATERIAL_YOU,
            AppIconManager.resolveEffectiveVariant(AppIconMode.MATERIAL_YOU, 10, 31, "nl", "nl")
        )
    }
}
