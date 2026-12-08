package com.kairo.agent

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.kairo.agent.ui.main.MainScreen
import com.kairo.agent.ui.main.SettingsCategory

@Composable
fun MainNavigation(
  requestedSettingsCategory: SettingsCategory? = null,
  onSettingsCategoryConsumed: () -> Unit = {},
  requestedDebugAction: String? = null,
  onDebugActionConsumed: () -> Unit = {}
) {
  val backStack = rememberNavBackStack(Main)

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider =
      entryProvider {
        entry<Main> {
          MainScreen(
            onItemClick = { navKey -> backStack.add(navKey) },
            requestedSettingsCategory = requestedSettingsCategory,
            onSettingsCategoryConsumed = onSettingsCategoryConsumed,
            requestedDebugAction = requestedDebugAction,
            onDebugActionConsumed = onDebugActionConsumed
          )
        }
      },
  )
}
