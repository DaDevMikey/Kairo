package com.kairo.agent

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kairo.agent.ui.components.ExternalAccessKind
import com.kairo.agent.ui.components.ExternalAccessRequest
import com.kairo.agent.ui.components.ExternalAccessWarningDialog
import com.kairo.agent.ui.components.requestExternalAccessOrRun
import com.kairo.agent.ui.main.MainScreenViewModel
import com.kairo.agent.ui.main.UpdateScreen
import com.kairo.agent.ui.theme.GemmATheme

class UpdatesActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.kairo.agent.data.LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val checkOnStart = intent.getBooleanExtra(EXTRA_CHECK_ON_START, false)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            GemmATheme(darkTheme = true) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0B0C0E)) {
                    val context = LocalContext.current
                    val viewModel: MainScreenViewModel = viewModel {
                        MainScreenViewModel.create(context, isPrimaryChatHost = false)
                    }
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    var pendingNetworkRequest by remember { mutableStateOf<ExternalAccessRequest?>(null) }

                    LaunchedEffect(checkOnStart) {
                        if (checkOnStart) {
                            viewModel.checkForUpdates(isStartup = false)
                        }
                    }

                    LifecycleResumeEffect(Unit) {
                        viewModel.reloadSettings()
                        viewModel.verifyPendingUpdatesOnForeground(context)
                        onPauseOrDispose {}
                    }

                    pendingNetworkRequest?.let { req ->
                        ExternalAccessWarningDialog(
                            request = req,
                            onDismiss = {
                                pendingNetworkRequest = null
                                viewModel.reloadSettings()
                            }
                        )
                    }

                    UpdateScreen(
                        isChecking = state.isCheckingUpdates,
                        updateStatus = state.updateStatus,
                        onBack = { finish() },
                        onCheckUpdates = { viewModel.checkForUpdates(isStartup = false) },
                        onIgnoreVersion = { ver ->
                            viewModel.updateSettings(state.settings.copy(ignoredUpdateVersion = ver))
                        },
                        onOpenUrl = { url ->
                            requestExternalAccessOrRun(
                                context,
                                ExternalAccessRequest(
                                    kind = ExternalAccessKind.EXTERNAL_LINK,
                                    urlOrHost = url,
                                    onConfirm = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    }
                                )
                            ) { pendingNetworkRequest = it }
                        }
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_CHECK_ON_START = "check_on_start"
    }
}
