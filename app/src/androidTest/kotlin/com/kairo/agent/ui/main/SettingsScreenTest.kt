package com.kairo.agent.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.kairo.agent.engine.ModelAvailability
import com.kairo.agent.ui.theme.GemmATheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** UI tests verifying Settings category hub navigation and submenu back flow. */
class SettingsScreenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun categoryHubNavigatesIntoSubmenuAndBackToHub() {
        var exitedSettings = 0
        rule.setContent {
            GemmATheme(darkTheme = true) {
                SettingsScreen(
                    state = GemmAHomeState(availability = ModelAvailability.AVAILABLE),
                    wakeWordEnabled = false,
                    onBack = { exitedSettings++ },
                    onUpdateSettings = {},
                    onToggleWakeWord = {},
                    onOpenMemory = {},
                    onOpenConnections = {},
                    onOpenReleaseNotes = {},
                    onCheckUpdates = {},
                    onReplayTour = {},
                    onOpenUrl = {}
                )
            }
        }

        rule.onNodeWithText("AI Engine & Servers").assertIsDisplayed()
        rule.onNodeWithText("Language & Assistant").assertIsDisplayed()
        rule.onNodeWithText("Memory & Connections").assertIsDisplayed()
        rule.onNodeWithText("Remote Control & UI Automation").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Plugins & Extensions").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Updates, Setup & About").performScrollTo().assertIsDisplayed()

        rule.onNodeWithText("AI Engine & Servers").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Backend Mode").assertIsDisplayed()
        rule.onNodeWithText("MCP Servers (HTTP)").performScrollTo().assertIsDisplayed()
        assertEquals(0, exitedSettings)

        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Language & Assistant").assertIsDisplayed()
        assertEquals(0, exitedSettings)

        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitForIdle()
        assertEquals(1, exitedSettings)
    }
}
