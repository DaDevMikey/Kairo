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
    fun `manual override bypasses seasonal auto logic except dutch-only sinterklaas`() {
        assertEquals(
            AppIconMode.DUTCH_FLAG,
            AppIconManager.resolveEffectiveVariant(AppIconMode.DUTCH_FLAG, 12, 25, "en", "en")
        )
        assertEquals(
            AppIconMode.MATERIAL_YOU,
            AppIconManager.resolveEffectiveVariant(AppIconMode.MATERIAL_YOU, 10, 31, "nl", "nl")
        )
        assertEquals(
            AppIconMode.SINTERKLAAS,
            AppIconManager.resolveEffectiveVariant(AppIconMode.SINTERKLAAS, 6, 1, "nl", "en")
        )
        assertEquals(
            AppIconMode.DEFAULT,
            AppIconManager.resolveEffectiveVariant(AppIconMode.SINTERKLAAS, 6, 1, "en", "en")
        )
    }

    @Test
    fun `automatic icon covers all seasonal dates and falls back to default`() {
        // Outside all seasonal windows
        assertEquals(AppIconMode.DEFAULT, AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 4, 27, "nl", "nl"))
        assertEquals(AppIconMode.DEFAULT, AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 7, 15, "en", "en"))
        // Halloween Oct 31
        assertEquals(AppIconMode.HALLOWEEN, AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 10, 31, "en", "en"))
        assertEquals(AppIconMode.DEFAULT, AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 10, 30, "en", "en"))
        // Sinterklaas Nov 15 - Dec 5 (Dutch only)
        assertEquals(AppIconMode.SINTERKLAAS, AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 11, 15, "nl", "en"))
        assertEquals(AppIconMode.SINTERKLAAS, AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 12, 5, "nl", "en"))
        assertEquals(AppIconMode.DEFAULT, AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 12, 6, "nl", "en"))
        assertEquals(AppIconMode.DEFAULT, AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 11, 20, "en", "en"))
        // Christmas Dec 15 - Dec 26
        assertEquals(AppIconMode.CHRISTMAS, AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 12, 15, "en", "en"))
        assertEquals(AppIconMode.CHRISTMAS, AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 12, 26, "nl", "nl"))
        assertEquals(AppIconMode.DEFAULT, AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 12, 27, "en", "en"))
        // New Year Dec 31 - Jan 1
        assertEquals(AppIconMode.NEW_YEAR, AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 12, 31, "en", "en"))
        assertEquals(AppIconMode.NEW_YEAR, AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 1, 1, "en", "en"))
        assertEquals(AppIconMode.DEFAULT, AppIconManager.resolveEffectiveVariant(AppIconMode.AUTO, 1, 2, "en", "en"))
    }

    @Test
    fun `seasonal easter eggs trigger by date and season regardless of icon`() {
        // King's Day (April 27)
        assertEquals(
            IconEasterEgg.KINGS_DAY_CONFETTI,
            AppIconManager.resolveEasterEgg(4, 27, "en", "en", christmasSnowEnabled = true)
        )
        assertEquals(
            IconEasterEgg.NONE,
            AppIconManager.resolveEasterEgg(4, 28, "nl", "nl", christmasSnowEnabled = true)
        )
        // Sinterklaas (Dec 5, Dutch only) -> non-Dutch falls through to winter snow
        assertEquals(
            IconEasterEgg.SINTERKLAAS_TREATS,
            AppIconManager.resolveEasterEgg(12, 5, "nl", "en", christmasSnowEnabled = true)
        )
        assertEquals(
            IconEasterEgg.CHRISTMAS_SNOW,
            AppIconManager.resolveEasterEgg(12, 5, "en", "en", christmasSnowEnabled = true)
        )
        assertEquals(
            IconEasterEgg.NONE,
            AppIconManager.resolveEasterEgg(12, 5, "en", "en", christmasSnowEnabled = false)
        )
        // Winter snow (Dec, Jan, Feb) when enabled, NONE when toggled off
        assertEquals(
            IconEasterEgg.CHRISTMAS_SNOW,
            AppIconManager.resolveEasterEgg(12, 14, "en", "en", christmasSnowEnabled = true)
        )
        assertEquals(
            IconEasterEgg.CHRISTMAS_SNOW,
            AppIconManager.resolveEasterEgg(1, 20, "nl", "nl", christmasSnowEnabled = true)
        )
        assertEquals(
            IconEasterEgg.CHRISTMAS_SNOW,
            AppIconManager.resolveEasterEgg(2, 28, "en", "en", christmasSnowEnabled = true)
        )
        assertEquals(
            IconEasterEgg.NONE,
            AppIconManager.resolveEasterEgg(12, 14, "en", "en", christmasSnowEnabled = false)
        )
        assertEquals(
            IconEasterEgg.NONE,
            AppIconManager.resolveEasterEgg(7, 15, "en", "en", christmasSnowEnabled = true)
        )
        // New Year (Jan 1) takes priority over winter snow
        assertEquals(
            IconEasterEgg.NEW_YEAR_FIREWORKS,
            AppIconManager.resolveEasterEgg(1, 1, "en", "en", christmasSnowEnabled = true)
        )
        assertEquals(
            IconEasterEgg.CHRISTMAS_SNOW,
            AppIconManager.resolveEasterEgg(12, 31, "en", "en", christmasSnowEnabled = true)
        )
        // Halloween (Oct 31)
        assertEquals(
            IconEasterEgg.HALLOWEEN_SPOOKY,
            AppIconManager.resolveEasterEgg(10, 31, "en", "en", christmasSnowEnabled = true)
        )
    }

    @Test
    fun `debug date simulator and effect override control currentEffectiveVariant and currentEasterEgg`() {
        val halloweenSim = AgentSettings(
            appIconMode = AppIconMode.AUTO,
            debugDateMonth = 10,
            debugDateDay = 31
        )
        assertEquals(AppIconMode.HALLOWEEN, AppIconManager.currentEffectiveVariant(halloweenSim))
        assertEquals(IconEasterEgg.HALLOWEEN_SPOOKY, AppIconManager.currentEasterEgg(halloweenSim))

        val forcedOff = halloweenSim.copy(debugEasterEggOverride = "NONE")
        assertEquals(IconEasterEgg.NONE, AppIconManager.currentEasterEgg(forcedOff))

        val forcedFireworks = halloweenSim.copy(debugEasterEggOverride = IconEasterEgg.NEW_YEAR_FIREWORKS.name)
        assertEquals(IconEasterEgg.NEW_YEAR_FIREWORKS, AppIconManager.currentEasterEgg(forcedFireworks))
    }
}
