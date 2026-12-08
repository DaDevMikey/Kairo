package com.kairo.agent

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kairo.agent.service.WakeWordService
import com.kairo.agent.ui.components.ExternalAccessKind
import com.kairo.agent.ui.components.ExternalAccessRequest
import com.kairo.agent.ui.components.ExternalAccessWarningDialog
import com.kairo.agent.ui.components.requestExternalAccessOrRun
import com.kairo.agent.data.ChatExportFormatter
import com.kairo.agent.data.ExportFormat
import com.kairo.agent.ui.main.ConnectionsSheet
import com.kairo.agent.ui.main.MainScreenViewModel
import com.kairo.agent.ui.main.MemorySheet
import com.kairo.agent.ui.main.ReleaseNotesSheet
import com.kairo.agent.ui.main.SettingsCategory
import com.kairo.agent.ui.main.SettingsScreen
import com.kairo.agent.ui.main.openDefaultAssistantSettings
import com.kairo.agent.ui.theme.GemmATheme
import com.kairo.agent.update.UpdateChecker

class SettingsActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.kairo.agent.data.LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialCategory = intent.getStringExtra(EXTRA_CATEGORY)
            ?.let { raw -> runCatching { SettingsCategory.valueOf(raw) }.getOrNull() }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            GemmATheme(darkTheme = true) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0B0C0E)) {
                    val context = LocalContext.current
                    val viewModel: MainScreenViewModel = viewModel { MainScreenViewModel.create(context) }
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val wakeWordRunning by WakeWordService.isRunning.collectAsStateWithLifecycle()
                    var pendingNetworkRequest by remember { mutableStateOf<ExternalAccessRequest?>(null) }
                    var showReleaseNotesSheet by remember { mutableStateOf(false) }
                    var showConnectionsSheet by remember { mutableStateOf(false) }
                    var showMemorySheet by remember { mutableStateOf(false) }
                    var liveSheetFraction by remember { mutableFloatStateOf(0f) }

                    val connPermLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestMultiplePermissions()
                    ) { _ -> }

                    val wakePermissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestMultiplePermissions()
                    ) { results ->
                        val micOk = results[Manifest.permission.RECORD_AUDIO] == true ||
                            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (micOk) WakeWordService.start(context)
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

                    SettingsScreen(
                        state = state,
                        wakeWordEnabled = wakeWordRunning,
                        onBack = { finish() },
                        onUpdateSettings = viewModel::updateSettings,
                        onToggleWakeWord = { enable ->
                            if (!enable) {
                                WakeWordService.stop(context)
                            } else if ("mic" in state.settings.disabledConnections) {
                                Toast.makeText(context, getString(R.string.conn_mic_disabled_msg), Toast.LENGTH_SHORT).show()
                            } else {
                                val needed = buildList {
                                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                                        add(Manifest.permission.RECORD_AUDIO)
                                    }
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        add(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                                if (needed.isEmpty()) WakeWordService.start(context)
                                else wakePermissionLauncher.launch(needed.toTypedArray())
                            }
                        },
                        onOpenMemory = { showMemorySheet = true },
                        onOpenConnections = { showConnectionsSheet = true },
                        onOpenReleaseNotes = { showReleaseNotesSheet = true },
                        onCheckUpdates = {
                            requestExternalAccessOrRun(
                                context,
                                ExternalAccessRequest(
                                    kind = ExternalAccessKind.UPDATE_CHECK,
                                    urlOrHost = UpdateChecker.LATEST_RELEASE_API,
                                    onConfirm = {
                                        startActivity(
                                            Intent(context, UpdatesActivity::class.java)
                                                .putExtra(UpdatesActivity.EXTRA_CHECK_ON_START, true)
                                        )
                                    }
                                )
                            ) { pendingNetworkRequest = it }
                        },
                        onReplayTour = {
                            startActivity(
                                Intent(context, MainActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                    .putExtra(MainActivity.EXTRA_DEBUG_ACTION, MainActivity.DEBUG_ACTION_REPLAY_TOUR)
                            )
                            finish()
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
                                                Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    }
                                )
                            ) { pendingNetworkRequest = it }
                        },
                        onSaveMacro = viewModel::saveMacro,
                        onDeleteMacro = viewModel::deleteMacro,
                        onOpenAbout = { startActivity(Intent(context, AboutActivity::class.java)) },
                        onCheckPluginUpdates = { viewModel.checkPluginUpdates(isBackground = false) },
                        onOpenAssistantSettings = { openDefaultAssistantSettings(context) },
                        initialCategory = initialCategory
                    )

                    if (showMemorySheet) {
                        MemorySheet(
                            state = state,
                            onAddMemory = viewModel::addMemory,
                            onDeleteMemory = viewModel::deleteMemory,
                            onClearMemories = viewModel::clearMemories,
                            onExportMemories = { fmt ->
                                val content = ChatExportFormatter.formatMemories(state.memories, fmt)
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, content)
                                }
                                runCatching { startActivity(Intent.createChooser(send, getString(R.string.memory_sheet_title))) }
                            },
                            onSheetFraction = { liveSheetFraction = it },
                            onDismiss = { showMemorySheet = false }
                        )
                    }

                    if (showConnectionsSheet) {
                        ConnectionsSheet(
                            healthConnectGranted = state.healthConnectGranted,
                            disabledConnections = state.settings.disabledConnections,
                            onToggleConnectionEnabled = { key, enabled ->
                                val updated = if (enabled) {
                                    state.settings.disabledConnections - key
                                } else {
                                    state.settings.disabledConnections + key
                                }
                                viewModel.updateSettings(state.settings.copy(disabledConnections = updated))
                                if (key == "mic" && !enabled && wakeWordRunning) {
                                    WakeWordService.stop(context)
                                }
                            },
                            onMicClick = { connPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) },
                            onGrantLocation = {
                                connPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            onGrantContacts = { connPermLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS)) },
                            onGrantCall = { connPermLauncher.launch(arrayOf(Manifest.permission.CALL_PHONE)) },
                            onOpenNotificationAccess = {
                                runCatching {
                                    startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                }
                            },
                            onGrantHealthConnect = {
                                runCatching {
                                    startActivity(Intent("androidx.health.ACTION_HEALTH_CONNECT_SETTINGS"))
                                }
                            },
                            onSheetFraction = { liveSheetFraction = it },
                            onDismiss = { showConnectionsSheet = false }
                        )
                    }

                    if (showReleaseNotesSheet) {
                        ReleaseNotesSheet(
                            state = state,
                            onFetchReleaseNotes = {
                                requestExternalAccessOrRun(
                                    context,
                                    ExternalAccessRequest(
                                        kind = ExternalAccessKind.ONLINE_RELEASE_NOTES,
                                        urlOrHost = UpdateChecker.RELEASES_LIST_API,
                                        onConfirm = viewModel::fetchReleaseNotes
                                    )
                                ) { pendingNetworkRequest = it }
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
                                                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }
                                        }
                                    )
                                ) { pendingNetworkRequest = it }
                            },
                            onSheetFraction = { liveSheetFraction = it },
                            onDismiss = { showReleaseNotesSheet = false }
                        )
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_CATEGORY = "settings_category"
    }
}
