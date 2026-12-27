package com.kairo.agent.ui.main

import android.widget.Toast
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kairo.agent.R
import com.kairo.agent.agent.McpClientManager
import com.kairo.agent.data.AgentSettings
import com.kairo.agent.data.AgentSettingsStore
import com.kairo.agent.data.CustomMacro
import com.kairo.agent.data.EngineBackendMode
import com.kairo.agent.data.KairoPlugin
import com.kairo.agent.data.LocaleHelper
import com.kairo.agent.data.PluginCategory
import com.kairo.agent.data.PluginManager
import com.kairo.agent.service.KairoAccessibilityService
import com.kairo.agent.ui.components.ExternalAccessKind
import com.kairo.agent.ui.components.ExternalAccessRequest
import com.kairo.agent.ui.components.ExternalAccessWarningDialog
import com.kairo.agent.ui.components.KairoAlertDialog as AlertDialog
import com.kairo.agent.ui.components.KairoButton as Button
import com.kairo.agent.ui.components.KairoIcon as Icon
import com.kairo.agent.ui.components.KairoSurface as Surface
import com.kairo.agent.ui.components.kairoCornerShape
import com.kairo.agent.ui.components.rememberPluginRevision
import com.kairo.agent.ui.components.requestExternalAccessOrRun
import com.kairo.agent.ui.components.resetSuppressedExternalWarnings
import com.kairo.agent.ui.theme.LocalActiveThemePackage
import com.kairo.agent.ui.theme.LocalKairoPalette
import com.kairo.agent.ui.theme.LocalSesl9Enabled
import com.kairo.agent.ui.theme.oneUiSurfaceRim
import com.kairo.agent.update.AppEdition
import com.kairo.agent.update.PluginUpdateInfo
import com.kairo.agent.update.UpdateCheckResult
import com.kairo.agent.update.UpdateChecker
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

enum class SettingsCategory {
    ENGINE,
    ASSISTANT,
    CUSTOMIZATION,
    DATA_PERMISSIONS,
    REMOTE,
    PLUGINS,
    UPDATES_ABOUT
}

private data class SettingsCategoryItem(
    val category: SettingsCategory,
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val accentSubtitle: Color? = null,
    val badgeText: String? = null,
    val onClickOverride: (() -> Unit)? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: GemmAHomeState,
    wakeWordEnabled: Boolean,
    onBack: () -> Unit,
    onUpdateSettings: (AgentSettings) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onOpenMemory: () -> Unit,
    onOpenConnections: () -> Unit,
    onOpenReleaseNotes: () -> Unit,
    onCheckUpdates: () -> Unit,
    onReplayTour: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onSaveMacro: (CustomMacro) -> Unit = {},
    onDeleteMacro: (String) -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onCheckPluginUpdates: () -> Unit = {},
    onOpenAssistantSettings: () -> Unit = {},
    initialCategory: SettingsCategory? = null
) {
    var currentCategory by rememberSaveable(initialCategory) { mutableStateOf(initialCategory) }
    var selectedInlinePluginPkg by rememberSaveable { mutableStateOf<String?>(null) }
    val handleBack: () -> Unit = {
        if (selectedInlinePluginPkg != null) {
            selectedInlinePluginPkg = null
        } else if (currentCategory != null) {
            currentCategory = null
        } else {
            onBack()
        }
    }

    var backProgress by remember { mutableFloatStateOf(0f) }
    var backSwipeEdge by remember { mutableIntStateOf(0) }
    PredictiveBackHandler { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                backProgress = backEvent.progress.coerceIn(0f, 1f)
                backSwipeEdge = backEvent.swipeEdge
            }
            backProgress = 0f
            handleBack()
        } catch (_: CancellationException) {
            backProgress = 0f
        }
    }

    val palette = LocalKairoPalette.current
    val oneUi = LocalSesl9Enabled.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val successColor = Color(0xFF81C995)
    val warningColor = Color(0xFFFFB74D)

    LaunchedEffect(currentCategory) {
        scrollBehavior.state.heightOffset = 0f
    }

    // Reactive plugin discovery & update state shared cleanly between the Hub badges and Plugins submenu.
    var localPluginBump by remember { mutableIntStateOf(0) }
    val observedRevision = rememberPluginRevision()
    val pluginRevision = observedRevision + localPluginBump
    val plugins = remember(ctx, pluginRevision) { PluginManager.discoverPlugins(ctx) }
    var pendingLangInstant by remember { mutableStateOf<KairoPlugin?>(null) }
    var pendingWarningPlugin by remember { mutableStateOf<KairoPlugin?>(null) }
    var pendingExternalAccess by remember { mutableStateOf<ExternalAccessRequest?>(null) }
    var downloadingPluginPkg by remember { mutableStateOf<String?>(null) }
    var showManageMacros by remember { mutableStateOf(false) }
    val pluginsUpToDateMsg = stringResource(R.string.plugin_up_to_date)
    val pluginOpenFailedMsg = stringResource(R.string.plugin_open_failed_toast)

    var showCloudWarningStep by remember { mutableIntStateOf(0) }
    if (showCloudWarningStep == 1) {
        AlertDialog(
            onDismissRequest = { showCloudWarningStep = 0 },
            containerColor = palette.surface,
            titleContentColor = warningColor,
            textContentColor = onSurface,
            title = { Text(stringResource(R.string.settings_cloud_warn1_title), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.settings_cloud_warn1_body, state.settings.cloudEndpointUrl)) },
            confirmButton = {
                Button(onClick = { showCloudWarningStep = 2 }) {
                    Text(stringResource(R.string.continue_label))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCloudWarningStep = 0 }) {
                    Text(stringResource(R.string.cancel), color = onSurfaceVariant)
                }
            }
        )
    } else if (showCloudWarningStep == 2) {
        AlertDialog(
            onDismissRequest = { showCloudWarningStep = 0 },
            containerColor = palette.surface,
            titleContentColor = MaterialTheme.colorScheme.error,
            textContentColor = onSurface,
            title = { Text(stringResource(R.string.settings_cloud_warn2_title), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.settings_cloud_warn2_body)) },
            confirmButton = {
                Button(onClick = {
                    showCloudWarningStep = 0
                    onUpdateSettings(state.settings.copy(backendMode = EngineBackendMode.CLOUD_AI))
                }) {
                    Text(stringResource(R.string.settings_cloud_enable_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCloudWarningStep = 0 }) {
                    Text(stringResource(R.string.cancel), color = onSurfaceVariant)
                }
            }
        )
    }

    pendingLangInstant?.let { langPlugin ->
        val code = langPlugin.langCode ?: "en"
        AlertDialog(
            onDismissRequest = { pendingLangInstant = null },
            containerColor = palette.surface,
            titleContentColor = onSurface,
            textContentColor = onSurfaceVariant,
            title = { Text(stringResource(R.string.plugin_use_lang_title, langPlugin.name), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.plugin_use_lang_body, langPlugin.name)) },
            confirmButton = {
                Button(onClick = {
                    pendingLangInstant = null
                    onUpdateSettings(state.settings.copy(appLanguage = code, preferredLanguage = code))
                    LocaleHelper.applyAppLanguage(ctx, code, recreateActivity = true)
                }) { Text(stringResource(R.string.plugin_use_now)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingLangInstant = null }) {
                    Text(stringResource(R.string.plugin_enable_only), color = onSurfaceVariant)
                }
            }
        )
    }

    pendingWarningPlugin?.let { warnPlugin ->
        val catLabel = when (warnPlugin.category) {
            PluginCategory.THEME -> stringResource(R.string.plugin_cat_themes)
            PluginCategory.ADDON -> stringResource(R.string.plugin_cat_addons)
            PluginCategory.LANGUAGE_PACK -> stringResource(R.string.plugin_cat_language_packs)
        }
        AlertDialog(
            onDismissRequest = { pendingWarningPlugin = null },
            containerColor = palette.surface,
            titleContentColor = warningColor,
            textContentColor = onSurface,
            title = { Text(stringResource(R.string.plugin_warning_title, warnPlugin.name), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.plugin_warning_body, catLabel)) },
            confirmButton = {
                Button(onClick = {
                    PluginManager.setPluginEnabled(ctx, warnPlugin, true)
                    localPluginBump++
                    pendingWarningPlugin = null
                }) { Text(stringResource(R.string.plugin_warning_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingWarningPlugin = null }) {
                    Text(stringResource(R.string.cancel), color = onSurfaceVariant)
                }
            }
        )
    }

    pendingExternalAccess?.let { req ->
        ExternalAccessWarningDialog(
            request = req,
            onDismiss = {
                pendingExternalAccess = null
                val latest = AgentSettingsStore(ctx).load()
                if (latest.suppressedExternalWarnings != state.settings.suppressedExternalWarnings) {
                    onUpdateSettings(latest)
                }
            }
        )
    }

    if (showManageMacros) {
        ManageMacrosDialog(
            macros = state.customMacros,
            onSaveMacro = onSaveMacro,
            onDeleteMacro = onDeleteMacro,
            onDismiss = { showManageMacros = false }
        )
    }

    val selectedInlinePlugin = selectedInlinePluginPkg?.let { pkg -> plugins.firstOrNull { it.packageName == pkg } }

    val topTitle = when (currentCategory) {
        null -> stringResource(R.string.settings_title)
        SettingsCategory.ENGINE -> stringResource(R.string.settings_section_engine)
        SettingsCategory.ASSISTANT -> stringResource(R.string.settings_cat_assistant)
        SettingsCategory.CUSTOMIZATION -> stringResource(R.string.settings_cat_customization)
        SettingsCategory.DATA_PERMISSIONS -> stringResource(R.string.settings_section_data)
        SettingsCategory.REMOTE -> stringResource(R.string.remote_section_title)
        SettingsCategory.PLUGINS -> selectedInlinePlugin?.name ?: stringResource(R.string.plugins_section_title)
        SettingsCategory.UPDATES_ABOUT -> stringResource(R.string.settings_cat_updates_about)
    }

    val isTopBarFloating by remember(oneUi, scrollBehavior) {
        derivedStateOf { oneUi && scrollBehavior.state.collapsedFraction > 0.35f }
    }

    val predictiveBackModifier = Modifier
        .graphicsLayer {
            val scale = 1f - (backProgress * 0.08f)
            scaleX = scale
            scaleY = scale
            translationX = if (backSwipeEdge == 0) backProgress * 48f else -backProgress * 48f
            alpha = 1f - (backProgress * 0.15f)
        }
        .clip(RoundedCornerShape((backProgress * 28f).dp))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (currentCategory == null) predictiveBackModifier else Modifier)
            .background(palette.bg)
            .statusBarsPadding()
            .then(if (oneUi) Modifier.nestedScroll(scrollBehavior.nestedScrollConnection) else Modifier)
    ) {
        if (oneUi) {
            LargeTopAppBar(
                title = {
                    Text(
                        text = topTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (isTopBarFloating) {
                        Surface(
                            color = palette.surface.copy(alpha = 0.94f),
                            shape = androidx.compose.foundation.shape.CircleShape,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(40.dp)
                                .oneUiSurfaceRim(20.dp)
                        ) {
                            IconButton(onClick = handleBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                            }
                        }
                    } else {
                        IconButton(onClick = handleBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.bg,
                    scrolledContainerColor = Color.Transparent,
                    navigationIconContentColor = onSurface,
                    titleContentColor = onSurface
                ),
                scrollBehavior = scrollBehavior
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = handleBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = onSurface
                    )
                }
                Text(
                    text = topTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        AnimatedContent(
            targetState = currentCategory,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(if (currentCategory != null) predictiveBackModifier else Modifier),
            transitionSpec = {
                val enteringSubmenu = targetState != null && initialState == null
                val dxSign = if (enteringSubmenu) 1 else -1
                (slideInHorizontally(tween(220)) { width -> dxSign * (width / 5) } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(180)) { width -> -dxSign * (width / 8) } + fadeOut(tween(160)))
            },
            label = "settings_category_route"
        ) { category ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (category) {
                    null -> SettingsHubContent(
                        state = state,
                        plugins = plugins,
                        pluginRevision = pluginRevision,
                        successColor = successColor,
                        onSelectCategory = { currentCategory = it }
                    )

                    SettingsCategory.ENGINE -> EngineSettingsSubmenu(
                        settings = state.settings,
                        onUpdateSettings = onUpdateSettings,
                        onRequestCloudWarning = { showCloudWarningStep = 1 },
                        onRequestMcpWarning = { hosts, proceed ->
                            requestExternalAccessOrRun(
                                ctx,
                                ExternalAccessRequest(
                                    kind = ExternalAccessKind.MCP_CONNECTION,
                                    urlOrHost = hosts,
                                    onConfirm = proceed
                                )
                            ) { pendingExternalAccess = it }
                        },
                        scope = scope
                    )

                    SettingsCategory.ASSISTANT -> AssistantSettingsSubmenu(
                        settings = state.settings,
                        macrosCount = state.customMacros.size,
                        wakeWordEnabled = wakeWordEnabled,
                        onUpdateSettings = onUpdateSettings,
                        onToggleWakeWord = onToggleWakeWord,
                        onManageMacros = { showManageMacros = true },
                        onOpenAssistantSettings = onOpenAssistantSettings
                    )

                    SettingsCategory.CUSTOMIZATION -> CustomizationSettingsSubmenu(
                        settings = state.settings,
                        onUpdateSettings = onUpdateSettings
                    )

                    SettingsCategory.DATA_PERMISSIONS -> DataPermissionsSubmenu(
                        memoriesCount = state.memories.size,
                        suppressedWarningsCount = state.settings.suppressedExternalWarnings.size,
                        autoDismissWarnings = state.settings.autoDismissExternalWarnings,
                        onToggleAutoDismissWarnings = { enabled ->
                            onUpdateSettings(state.settings.copy(autoDismissExternalWarnings = enabled))
                        },
                        onRestoreWarnings = {
                            resetSuppressedExternalWarnings(ctx)
                            onUpdateSettings(state.settings.copy(suppressedExternalWarnings = emptySet()))
                        },
                        onOpenMemory = onOpenMemory,
                        onOpenConnections = onOpenConnections,
                        onOpenAbout = onOpenAbout
                    )

                    SettingsCategory.REMOTE -> RemoteAutomationSubmenu(
                        settings = state.settings,
                        onUpdateSettings = onUpdateSettings
                    )

                    SettingsCategory.PLUGINS -> if (selectedInlinePlugin != null) {
                        PluginInlineSettingsSubmenu(
                            plugin = selectedInlinePlugin,
                            onOpenStandalone = {
                                if (!PluginManager.launchPluginConfigureActivity(ctx, selectedInlinePlugin)) {
                                    Toast.makeText(ctx, pluginOpenFailedMsg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    } else PluginsSettingsSubmenu(
                        plugins = plugins,
                        pluginRevision = pluginRevision,
                        pluginUpdates = state.pluginUpdates,
                        autoCheckPluginUpdates = state.settings.autoCheckPluginUpdates,
                        isCheckingPluginUpdates = state.isCheckingPluginUpdates,
                        pluginUpdateStatusMsg = if (state.lastPluginCheckWasUpToDate && state.pluginUpdates.isEmpty()) pluginsUpToDateMsg else null,
                        downloadingPluginPkg = downloadingPluginPkg,
                        onToggleAutoCheckPluginUpdates = { enable ->
                            if (enable) {
                                val hosts = plugins.mapNotNull { it.updateUrl?.takeIf { u -> u.isNotBlank() } }
                                    .ifEmpty { listOf(UpdateChecker.LATEST_RELEASE_API) }
                                    .distinct()
                                    .joinToString(", ")
                                pendingExternalAccess = ExternalAccessRequest(
                                    kind = ExternalAccessKind.PLUGIN_AUTO_UPDATE_TOGGLE,
                                    urlOrHost = hosts,
                                    onConfirm = {
                                        onUpdateSettings(state.settings.copy(autoCheckPluginUpdates = true))
                                        onCheckPluginUpdates()
                                    }
                                )
                            } else {
                                onUpdateSettings(state.settings.copy(autoCheckPluginUpdates = false))
                            }
                        },
                        onCheckPluginUpdates = {
                            val hosts = plugins.mapNotNull { it.updateUrl?.takeIf { u -> u.isNotBlank() } }
                                .distinct()
                                .joinToString(", ")
                                .ifBlank { UpdateChecker.RELEASES_PAGE_URL }
                            requestExternalAccessOrRun(
                                ctx,
                                ExternalAccessRequest(
                                    kind = ExternalAccessKind.PLUGIN_UPDATES,
                                    urlOrHost = hosts,
                                    onConfirm = onCheckPluginUpdates
                                )
                            ) { pendingExternalAccess = it }
                        },
                        onTogglePlugin = { plugin, checked ->
                            if (checked && plugin.requiresNonOpenSourceWarning) {
                                pendingWarningPlugin = plugin
                            } else {
                                PluginManager.setPluginEnabled(ctx, plugin, checked)
                                localPluginBump++
                                if (plugin.category == PluginCategory.LANGUAGE_PACK && checked) {
                                    pendingLangInstant = plugin
                                }
                            }
                        },
                        onOpenPluginConfigure = { plugin ->
                            if (plugin.supportsInlineSettings) {
                                selectedInlinePluginPkg = plugin.packageName
                            } else if (!PluginManager.launchPluginConfigureActivity(ctx, plugin)) {
                                Toast.makeText(ctx, pluginOpenFailedMsg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        onOpenPluginRelease = { updateInfo ->
                            com.kairo.agent.update.PendingUpdateTracker.recordPendingDownload(
                                ctx,
                                updateInfo.packageName,
                                updateInfo.latestVersion
                            )
                            onOpenUrl(updateInfo.releaseUrl)
                        },
                        onDownloadPluginUpdate = { plugin, updateInfo ->
                            com.kairo.agent.update.PendingUpdateTracker.recordPendingDownload(
                                ctx,
                                plugin.packageName,
                                updateInfo.latestVersion
                            )
                            val apkUrl = updateInfo.apkUrl
                            if (!AppEdition.allowInAppApkDownload || apkUrl.isNullOrBlank()) {
                                onOpenUrl(updateInfo.releaseUrl)
                            } else {
                                requestExternalAccessOrRun(
                                    ctx,
                                    ExternalAccessRequest(
                                        kind = ExternalAccessKind.APK_DOWNLOAD,
                                        urlOrHost = apkUrl,
                                        onConfirm = {
                                            downloadingPluginPkg = plugin.packageName
                                            scope.launch {
                                                val res = UpdateChecker(ctx).downloadAndInstallApk(
                                                    apkUrl = apkUrl,
                                                    fileName = "${plugin.packageName}-${updateInfo.latestVersion}.apk",
                                                    expectedPackageName = plugin.packageName,
                                                    expectedVersionName = updateInfo.latestVersion
                                                )
                                                downloadingPluginPkg = null
                                                if (res.isFailure) {
                                                    onOpenUrl(updateInfo.releaseUrl)
                                                }
                                            }
                                        }
                                    )
                                ) { pendingExternalAccess = it }
                            }
                        },
                        onTogglePluginScope = { plugin, scopeItem, granted ->
                            PluginManager.setPluginScopeGranted(ctx, plugin, scopeItem, granted)
                            localPluginBump++
                        },
                        onOpenUrl = onOpenUrl
                    )

                    SettingsCategory.UPDATES_ABOUT -> UpdatesAboutSubmenu(
                        state = state,
                        onUpdateSettings = onUpdateSettings,
                        onRequestStartupUpdatesWarning = { onEnable ->
                            pendingExternalAccess = ExternalAccessRequest(
                                kind = ExternalAccessKind.STARTUP_UPDATE_TOGGLE,
                                urlOrHost = UpdateChecker.LATEST_RELEASE_API,
                                onConfirm = onEnable
                            )
                        },
                        onCheckUpdates = onCheckUpdates,
                        onOpenReleaseNotes = onOpenReleaseNotes,
                        onReplayTour = onReplayTour,
                        onRerunSetup = {
                            onUpdateSettings(state.settings.copy(hasCompletedOnboarding = false))
                            onBack()
                        },
                        onOpenAbout = onOpenAbout,
                        onOpenUrl = onOpenUrl
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsHubContent(
    state: GemmAHomeState,
    plugins: List<KairoPlugin>,
    pluginRevision: Int,
    successColor: Color,
    onSelectCategory: (SettingsCategory) -> Unit
) {
    val ctx = LocalContext.current
    val activeThemePackage = LocalActiveThemePackage.current
    val onStr = stringResource(R.string.settings_state_on)
    val offStr = stringResource(R.string.settings_state_off)

    val backendLabel = when (state.settings.backendMode) {
        EngineBackendMode.AUTO -> stringResource(R.string.setup_backend_auto)
        EngineBackendMode.AICORE -> stringResource(R.string.setup_backend_aicore)
        EngineBackendMode.LOCAL_HTTP -> state.settings.localModelName.ifBlank { stringResource(R.string.setup_backend_local) }
        EngineBackendMode.CLOUD_AI -> "${stringResource(R.string.settings_engine_cloud)} (${state.settings.cloudModelName})"
    }
    val mcpCount = remember(state.settings.mcpServerUrls) {
        McpClientManager.parseServerUrls(state.settings.mcpServerUrls).size
    }
    val engineSummary = if (mcpCount > 0) {
        stringResource(R.string.settings_cat_engine_sub, backendLabel, mcpCount)
    } else {
        backendLabel
    }

    val langDisplay = when (state.settings.appLanguage.lowercase()) {
        "nl" -> "Nederlands"
        "de" -> "Deutsch"
        "ru" -> "Русский"
        "zh" -> "中文"
        else -> "English"
    }
    val assistantSummary = stringResource(R.string.settings_cat_assistant_sub, langDisplay)

    val dataSummary = stringResource(R.string.settings_cat_data_sub, state.memories.size)

    val lanStatus = if (state.settings.remoteControlEnabled) "$onStr (:${state.settings.remoteControlPort})" else offStr
    val accStatus = if (KairoAccessibilityService.isEnabled()) onStr else offStr
    val remoteSummary = stringResource(R.string.settings_cat_remote_sub, lanStatus, accStatus)

    val activePluginsCount = remember(plugins, pluginRevision, activeThemePackage) {
        plugins.count { plugin ->
            if (plugin.category == PluginCategory.THEME) activeThemePackage == plugin.packageName
            else PluginManager.isPluginEnabled(ctx, plugin)
        }
    }
    val pluginUpdateCount = state.pluginUpdates.size
    val pluginsSummary = when {
        plugins.isEmpty() -> stringResource(R.string.settings_cat_plugins_none)
        pluginUpdateCount > 0 -> stringResource(R.string.settings_cat_plugins_updates_sub, plugins.size, pluginUpdateCount)
        else -> stringResource(R.string.settings_cat_plugins_sub, plugins.size, activePluginsCount)
    }

    val appVersion = remember(ctx) {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.6.0" }
            .getOrDefault("1.6.0")
    }
    val updateAvailable = state.updateStatus as? UpdateCheckResult.UpdateAvailable
    val updatesSummary = if (updateAvailable != null) {
        stringResource(R.string.update_available_label, updateAvailable.latestVersion.removePrefix("v").removePrefix("V"))
    } else {
        stringResource(R.string.settings_cat_updates_sub, appVersion)
    }

    SettingsCategoryGroup(
        title = stringResource(R.string.settings_group_ai),
        items = listOf(
            SettingsCategoryItem(
                category = SettingsCategory.ENGINE,
                icon = Icons.Default.Psychology,
                title = stringResource(R.string.settings_section_engine),
                subtitle = engineSummary,
                accentSubtitle = if (state.settings.backendMode == EngineBackendMode.CLOUD_AI) MaterialTheme.colorScheme.error else null
            ),
            SettingsCategoryItem(
                category = SettingsCategory.ASSISTANT,
                icon = Icons.Default.Tune,
                title = stringResource(R.string.settings_cat_assistant),
                subtitle = assistantSummary
            )
        ),
        onSelectCategory = onSelectCategory
    )

    SettingsCategoryGroup(
        title = stringResource(R.string.settings_group_system),
        items = listOf(
            SettingsCategoryItem(
                category = SettingsCategory.DATA_PERMISSIONS,
                icon = Icons.Default.PrivacyTip,
                title = stringResource(R.string.settings_section_data),
                subtitle = dataSummary
            ),
            SettingsCategoryItem(
                category = SettingsCategory.REMOTE,
                icon = Icons.Default.Devices,
                title = stringResource(R.string.remote_section_title),
                subtitle = remoteSummary
            ),
            SettingsCategoryItem(
                category = SettingsCategory.PLUGINS,
                icon = Icons.Default.Extension,
                title = stringResource(R.string.plugins_section_title),
                subtitle = pluginsSummary,
                accentSubtitle = if (pluginUpdateCount > 0) successColor else null,
                badgeText = if (pluginUpdateCount > 0) pluginUpdateCount.toString() else null
            )
        ),
        onSelectCategory = onSelectCategory
    )

    val appItems = buildList {
        add(
            SettingsCategoryItem(
                category = SettingsCategory.CUSTOMIZATION,
                icon = Icons.Default.Palette,
                title = stringResource(R.string.settings_cat_customization),
                subtitle = stringResource(R.string.settings_cat_customization_sub)
            )
        )
        add(
            SettingsCategoryItem(
                category = SettingsCategory.UPDATES_ABOUT,
                icon = Icons.Default.SystemUpdate,
                title = stringResource(R.string.settings_cat_updates_about),
                subtitle = updatesSummary,
                accentSubtitle = if (updateAvailable != null) successColor else null
            )
        )
        if (state.settings.showDebugShortcut) {
            add(
                SettingsCategoryItem(
                    category = SettingsCategory.UPDATES_ABOUT,
                    icon = Icons.Default.BugReport,
                    title = stringResource(R.string.debug_tools_title),
                    subtitle = stringResource(R.string.debug_tools_sub),
                    onClickOverride = {
                        ctx.startActivity(android.content.Intent(ctx, com.kairo.agent.DebugMainActivity::class.java))
                    }
                )
            )
        }
    }

    SettingsCategoryGroup(
        title = stringResource(R.string.settings_group_app),
        items = appItems,
        onSelectCategory = onSelectCategory
    )
}

@Composable
private fun SettingsCategoryGroup(
    title: String,
    items: List<SettingsCategoryItem>,
    onSelectCategory: (SettingsCategory) -> Unit
) {
    val palette = LocalKairoPalette.current
    val haptics = LocalHapticFeedback.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    val cardShape = kairoCornerShape(palette.cornerDp.dp)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = palette.accent,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            color = palette.surface,
            shape = cardShape,
            modifier = Modifier
                .fillMaxWidth()
                .oneUiSurfaceRim(palette.cornerDp.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                items.forEachIndexed { index, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 66.dp)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                item.onClickOverride?.invoke() ?: onSelectCategory(item.category)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(kairoCornerShape(12.dp))
                                .background(palette.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = item.title,
                                color = onSurface,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.subtitle,
                                color = item.accentSubtitle ?: onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        item.badgeText?.let { badge ->
                            Surface(
                                color = palette.accent.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = badge,
                                    color = palette.accent,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (index < items.lastIndex) {
                        HorizontalDivider(
                            color = dividerColor,
                            modifier = Modifier.padding(start = 68.dp, end = 16.dp)
                        )
                    }
                }
            }
        }
    }
}
