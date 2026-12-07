package com.kairo.agent.ui.main

import com.kairo.agent.data.ChatRecord
import com.kairo.agent.data.OverlayHandoffHolder
import com.kairo.agent.data.OverlayHandoffTurn
import com.kairo.agent.engine.ModelAvailability
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainScreenViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        OverlayHandoffHolder.consumeTurns()
    }

    @Test
    fun homeState_defaultsToChecking() {
        val state = GemmAHomeState()
        assertEquals(ModelAvailability.CHECKING, state.availability)
    }

    @Test
    fun loadChatIntoView_resetsIncognitoMode() {
        val vm = MainScreenViewModel()
        vm.startNewChat(incognito = true)
        assertTrue(vm.state.value.incognitoMode)

        vm.loadChatIntoView(
            ChatRecord(
                id = "chat-1",
                prompt = "Hello",
                response = "Hi there"
            )
        )
        assertFalse(vm.state.value.incognitoMode)
        assertEquals(1, vm.state.value.activeTurns.size)
    }

    @Test
    fun consumeOverlayHandoff_resetsIncognitoMode() {
        val vm = MainScreenViewModel()
        vm.startNewChat(incognito = true)
        assertTrue(vm.state.value.incognitoMode)

        OverlayHandoffHolder.setTurns(
            listOf(OverlayHandoffTurn(prompt = "Screen check", response = "Summary"))
        )
        vm.consumeOverlayHandoff()
        assertFalse(vm.state.value.incognitoMode)
        assertEquals(1, vm.state.value.activeTurns.size)
    }
}
