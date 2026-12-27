package com.kairo.agent

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.kairo.agent.ui.main.SettingsCategory
import com.kairo.agent.ui.theme.GemmATheme

class MainActivity : ComponentActivity() {
    private var requestedSettingsCategory by mutableStateOf<SettingsCategory?>(null)
    private var requestedDebugAction by mutableStateOf<String?>(null)

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.kairo.agent.data.LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        consumeNavigationExtras(intent)
        val loadedSettings = com.kairo.agent.data.AgentSettingsStore(this).load()
        com.kairo.agent.data.AppIconManager.syncForSettings(this, loadedSettings)
        if (loadedSettings.remoteControlEnabled) {
            com.kairo.agent.remote.KairoRemoteService.syncWithSettings(this, true)
        }
        com.kairo.agent.service.ProactiveAgentWorker.schedule(this)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            GemmATheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF0B0C0E)
                ) {
                    MainNavigation(
                        requestedSettingsCategory = requestedSettingsCategory,
                        onSettingsCategoryConsumed = { requestedSettingsCategory = null },
                        requestedDebugAction = requestedDebugAction,
                        onDebugActionConsumed = { requestedDebugAction = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeNavigationExtras(intent)
        val loadedSettings = com.kairo.agent.data.AgentSettingsStore(this).load()
        com.kairo.agent.data.AppIconManager.syncForSettings(this, loadedSettings)
    }

    private fun consumeNavigationExtras(intent: Intent?) {
        intent?.getStringExtra(EXTRA_OPEN_SETTINGS_CATEGORY)?.let { rawCat ->
            intent.removeExtra(EXTRA_OPEN_SETTINGS_CATEGORY)
            requestedSettingsCategory = runCatching { SettingsCategory.valueOf(rawCat) }.getOrNull()
        }
        intent?.getStringExtra(EXTRA_DEBUG_ACTION)?.let { action ->
            intent.removeExtra(EXTRA_DEBUG_ACTION)
            requestedDebugAction = action
        }
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS_CATEGORY = "open_settings_category"
        const val EXTRA_DEBUG_ACTION = "debug_action"
        const val DEBUG_ACTION_REPLAY_TOUR = "replay_tour"
        const val DEBUG_ACTION_RERUN_SETUP = "rerun_setup"
    }
}
