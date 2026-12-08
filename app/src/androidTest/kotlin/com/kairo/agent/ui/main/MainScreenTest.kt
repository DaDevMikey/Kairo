package com.kairo.agent.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import com.kairo.agent.data.CustomMacro
import com.kairo.agent.engine.ModelAvailability
import com.kairo.agent.ui.theme.GemmATheme
import org.junit.Rule
import org.junit.Test

/** On-device UI instrumentation tests for [MainScreenContent]. */
class MainScreenTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private fun mountMainScreen(state: GemmAHomeState) {
        composeTestRule.setContent {
            GemmATheme(darkTheme = true) {
                MainScreenContent(
                    state = state,
                    isListening = false,
                    partialTranscript = "",
                    wakeWordEnabled = false,
                    onSendPrompt = {},
                    onNewChat = {},
                    onSelectChat = {},
                    onClearChats = {},
                    onAddMemory = {},
                    onDeleteMemory = {},
                    onClearMemories = {},
                    onToggleWakeWord = {},
                    onRefreshStatus = {},
                    onDownloadModel = {},
                    onWarmupModel = {},
                    onMicClick = {},
                    onOpenAssistantSettings = {}
                )
            }
        }
    }

    @Test
    fun brandAndGreeting_areDisplayed() {
        mountMainScreen(GemmAHomeState(availability = ModelAvailability.AVAILABLE))
        composeTestRule.onAllNodesWithText("Kairo").onFirst().assertIsDisplayed()
        composeTestRule.onNodeWithText("Let's get started").assertIsDisplayed()
    }

    @Test
    fun longChat_scrollsToVeryBottomAndSupportsJumpAndReuse() {
        val longHistoryTurn = (1..36).joinToString("\n\n") { idx ->
            "Paragraph $idx: Detailed on-device response line explaining Kairo workflow cleanly."
        }

        mountMainScreen(
            GemmAHomeState(
                availability = ModelAvailability.AVAILABLE,
                activeTurns = listOf(
                    ConversationTurn(
                        prompt = "Walk me through the full checklist",
                        response = longHistoryTurn
                    ),
                    ConversationTurn(
                        prompt = "Quick follow-up check",
                        response = "All checked! FINAL_BOTTOM_MARKER"
                    )
                )
            )
        )
        composeTestRule.waitForIdle()

        // Both the bottom marker and the latest turn's reload/reuse prompt button are visible cleanly.
        composeTestRule.onNodeWithText("FINAL_BOTTOM_MARKER", substring = true).assertIsDisplayed()
        composeTestRule.onAllNodesWithContentDescription("Edit & reuse prompt").onLast().assertIsDisplayed()

        // Scrolling upward reveals Jump to latest message, which returns cleanly to the bottom anchor.
        composeTestRule.onNodeWithText("FINAL_BOTTOM_MARKER", substring = true)
            .performTouchInput { swipeDown() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Jump to latest message").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("FINAL_BOTTOM_MARKER", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Jump to latest message").assertDoesNotExist()
    }

    @Test
    fun slashMacrosAndAttachMenu_renderExpectedActions() {
        val sampleMacro = CustomMacro(
            id = "m1",
            trigger = "morning",
            title = "Morning Brief",
            promptTemplate = "Summarize my schedule"
        )
        mountMainScreen(
            GemmAHomeState(
                availability = ModelAvailability.AVAILABLE,
                customMacros = listOf(sampleMacro)
            )
        )

        composeTestRule.onNode(hasSetTextAction()).performTextInput("/")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("/morning ★ Morning Brief").assertIsDisplayed()
        composeTestRule.onNodeWithText("+ Manage Macros").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("Attach photo or document").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Photo / Image").assertIsDisplayed()
        composeTestRule.onNodeWithText("PDF / Document").assertIsDisplayed()
    }

    @Test
    fun streamingAndSuggestionAppend_neverOverlapsOldReplyAndPinsToBottom() {
        var screenState by mutableStateOf(
            GemmAHomeState(
                availability = ModelAvailability.AVAILABLE,
                activeTurns = listOf(
                    ConversationTurn(
                        id = "turn-0",
                        prompt = "Walk me through the long guide",
                        response = (1..24).joinToString("\n\n") { i ->
                            "Paragraph $i: Streaming line from Turn 0 response."
                        },
                        isStreaming = true
                    )
                )
            )
        )

        composeTestRule.setContent {
            GemmATheme(darkTheme = true) {
                MainScreenContent(
                    state = screenState,
                    isListening = false,
                    partialTranscript = "",
                    wakeWordEnabled = false,
                    onSendPrompt = { promptText ->
                        val next = ConversationTurn(
                            id = "turn-${screenState.activeTurns.size}",
                            prompt = promptText,
                            response = "Suggestion reply completed at bottom TURN1_BOTTOM_MARKER",
                            isStreaming = false
                        )
                        screenState = screenState.copy(
                            activeTurns = screenState.activeTurns + next,
                            isGenerating = false
                        )
                    },
                    onNewChat = {},
                    onSelectChat = {},
                    onClearChats = {},
                    onAddMemory = {},
                    onDeleteMemory = {},
                    onClearMemories = {},
                    onToggleWakeWord = {},
                    onRefreshStatus = {},
                    onDownloadModel = {},
                    onWarmupModel = {},
                    onMicClick = {},
                    onOpenAssistantSettings = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Complete Turn 0 streaming with a bottom marker.
        screenState = screenState.copy(
            activeTurns = listOf(
                screenState.activeTurns.first().copy(
                    response = screenState.activeTurns.first().response + "\n\nTURN0_END_MARKER",
                    isStreaming = false
                )
            )
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("TURN0_END_MARKER", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Jump to latest message").assertDoesNotExist()

        // Open Quick Suggestions & tap the first suggestion chip ("Catch me up").
        composeTestRule.onNodeWithContentDescription("Modes & suggestions").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Catch me up").performClick()
        composeTestRule.waitForIdle()
        org.junit.Assert.assertEquals(2, screenState.activeTurns.size)

        val turn0EndBounds = composeTestRule.onNodeWithText("TURN0_END_MARKER", substring = true)
            .fetchSemanticsNode().boundsInRoot
        val turn1PromptBounds = composeTestRule.onNodeWithText(screenState.activeTurns.last().prompt)
            .fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(
            "Expected Turn 1 prompt top (${turn1PromptBounds.top}) >= Turn 0 response bottom (${turn0EndBounds.bottom})",
            turn1PromptBounds.top >= turn0EndBounds.bottom - 1f
        )
        composeTestRule.onNodeWithText("TURN1_BOTTOM_MARKER", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Jump to latest message").assertDoesNotExist()
    }
}
