package com.kairo.agent.ui.main

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kairo.agent.R
import com.kairo.agent.agent.McpClientManager
import com.kairo.agent.agent.PluginSettingItem
import com.kairo.agent.agent.PluginToolBridge
import com.kairo.agent.agent.isLoopbackServerUrl
import com.kairo.agent.data.AgentSettings
import com.kairo.agent.data.AgentSettingsStore
import com.kairo.agent.data.EngineBackendMode
import com.kairo.agent.data.KairoPlugin
import com.kairo.agent.data.PluginCategory
import com.kairo.agent.data.PluginManager
import com.kairo.agent.data.PluginScope
import com.kairo.agent.remote.KairoRemoteServer
import com.kairo.agent.remote.KairoRemoteService
import com.kairo.agent.service.KairoAccessibilityService
import com.kairo.agent.ui.components.KairoButton as Button
import com.kairo.agent.ui.components.KairoCircularProgressIndicator as CircularProgressIndicator
import com.kairo.agent.ui.components.KairoFilledTonalButton as FilledTonalButton
import com.kairo.agent.ui.components.KairoFilterChip as FilterChip
import com.kairo.agent.ui.components.KairoIcon as Icon
import com.kairo.agent.ui.components.KairoOutlinedButton as OutlinedButton
import com.kairo.agent.ui.components.KairoSurface as Surface
import com.kairo.agent.ui.components.KairoSwitch as Switch
import com.kairo.agent.ui.components.copyTextToClipboard
import com.kairo.agent.ui.components.kairoCornerShape
import com.kairo.agent.ui.theme.LocalActiveThemePackage
import com.kairo.agent.ui.theme.LocalKairoPalette
import com.kairo.agent.ui.theme.LocalSesl9Enabled
import com.kairo.agent.ui.theme.oneUiSurfaceRim
import com.kairo.agent.update.AppEdition
import com.kairo.agent.update.PluginUpdateInfo
import com.kairo.agent.update.UpdateCheckResult
import com.kairo.agent.update.UpdateChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun EngineSettingsSubmenu(
    settings: AgentSettings,
    onUpdateSettings: (AgentSettings) -> Unit,
    onRequestCloudWarning: () -> Unit,
    onRequestMcpWarning: (String, () -> Unit) -> Unit,
    scope: CoroutineScope
) {
    val ctx = LocalContext.current
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    val warningColor = Color(0xFFFFB74D)
    val cardShape = kairoCornerShape(palette.cornerDp.dp)

    val engineSavedMsg = stringResource(R.string.settings_engine_saved)
    val mcpNoUrlsMsg = stringResource(R.string.settings_mcp_no_urls)

    var localUrlDraft by remember(settings.localEndpointUrl) { mutableStateOf(settings.localEndpointUrl) }
    var localModelDraft by remember(settings.localModelName) { mutableStateOf(settings.localModelName) }
    var cloudUrlDraft by remember(settings.cloudEndpointUrl) { mutableStateOf(settings.cloudEndpointUrl) }
    var cloudModelDraft by remember(settings.cloudModelName) { mutableStateOf(settings.cloudModelName) }
    var cloudKeyDraft by remember(settings.cloudApiKey) { mutableStateOf(settings.cloudApiKey) }
    var showCloudKey by remember { mutableStateOf(false) }
    var mcpUrlsDraft by remember(settings.mcpServerUrls) { mutableStateOf(settings.mcpServerUrls) }
    var isTestingMcp by remember { mutableStateOf(false) }
    var mcpTestResult by remember { mutableStateOf<String?>(null) }
    val localDirty = localUrlDraft.trim() != settings.localEndpointUrl ||
        localModelDraft.trim() != settings.localModelName
    val cloudDirty = cloudUrlDraft.trim() != settings.cloudEndpointUrl ||
        cloudModelDraft.trim() != settings.cloudModelName ||
        cloudKeyDraft.trim() != settings.cloudApiKey
    val mcpDirty = mcpUrlsDraft.trim() != settings.mcpServerUrls

    Surface(
        color = palette.surface,
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .oneUiSurfaceRim(palette.cornerDp.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.setup_backend_mode),
                color = palette.accent,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    EngineBackendMode.AUTO to stringResource(R.string.setup_backend_auto),
                    EngineBackendMode.AICORE to stringResource(R.string.setup_backend_aicore),
                    EngineBackendMode.LOCAL_HTTP to stringResource(R.string.setup_backend_local),
                    EngineBackendMode.CLOUD_AI to stringResource(R.string.settings_engine_cloud)
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = settings.backendMode == mode,
                        onClick = {
                            if (mode == EngineBackendMode.CLOUD_AI && settings.backendMode != EngineBackendMode.CLOUD_AI) {
                                onRequestCloudWarning()
                            } else {
                                onUpdateSettings(settings.copy(backendMode = mode))
                            }
                        },
                        label = { Text(label) }
                    )
                }
            }

            if (settings.backendMode == EngineBackendMode.LOCAL_HTTP || settings.backendMode == EngineBackendMode.AUTO) {
                OutlinedTextField(
                    value = localUrlDraft,
                    onValueChange = { localUrlDraft = it },
                    label = { Text(stringResource(R.string.setup_local_endpoint_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = localModelDraft,
                    onValueChange = { localModelDraft = it },
                    label = { Text(stringResource(R.string.settings_local_model_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (localDirty) {
                    Text(
                        text = stringResource(R.string.settings_unsaved_hint),
                        color = warningColor,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                FilledTonalButton(
                    onClick = {
                        onUpdateSettings(
                            settings.copy(
                                localEndpointUrl = localUrlDraft.trim().ifBlank { settings.localEndpointUrl },
                                localModelName = localModelDraft.trim().ifBlank { settings.localModelName }
                            )
                        )
                        Toast.makeText(ctx, engineSavedMsg, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (localDirty) stringResource(R.string.btn_save_changes)
                        else stringResource(R.string.btn_save)
                    )
                }
            }

            if (settings.backendMode == EngineBackendMode.CLOUD_AI) {
                Text(
                    text = stringResource(R.string.cloud_ai_privacy_warning),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = cloudUrlDraft,
                    onValueChange = { cloudUrlDraft = it },
                    label = { Text(stringResource(R.string.settings_cloud_endpoint_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cloudModelDraft,
                    onValueChange = { cloudModelDraft = it },
                    label = { Text(stringResource(R.string.settings_cloud_model_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cloudKeyDraft,
                    onValueChange = { cloudKeyDraft = it },
                    label = { Text(stringResource(R.string.settings_cloud_key_label)) },
                    singleLine = true,
                    visualTransformation = if (showCloudKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showCloudKey = !showCloudKey }) {
                            Icon(
                                imageVector = if (showCloudKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showCloudKey) "Hide API key" else "Show API key"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (cloudDirty) {
                    Text(
                        text = stringResource(R.string.settings_unsaved_hint),
                        color = warningColor,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onUpdateSettings(
                                settings.copy(
                                    cloudEndpointUrl = cloudUrlDraft.trim().ifBlank { settings.cloudEndpointUrl },
                                    cloudModelName = cloudModelDraft.trim().ifBlank { settings.cloudModelName },
                                    cloudApiKey = cloudKeyDraft.trim()
                                )
                            )
                            Toast.makeText(ctx, engineSavedMsg, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            if (cloudDirty) stringResource(R.string.btn_save_changes)
                            else stringResource(R.string.btn_save)
                        )
                    }
                    OutlinedButton(
                        onClick = { onUpdateSettings(settings.copy(backendMode = EngineBackendMode.AUTO)) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.btn_disable_cloud))
                    }
                }
            }
        }
    }

    Surface(
        color = palette.surface,
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .oneUiSurfaceRim(palette.cornerDp.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_mcp_title),
                color = palette.accent,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.settings_mcp_hint),
                color = onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(
                value = mcpUrlsDraft,
                onValueChange = { mcpUrlsDraft = it },
                placeholder = { Text(stringResource(R.string.settings_mcp_placeholder)) },
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
            if (mcpDirty) {
                Text(
                    text = stringResource(R.string.settings_unsaved_hint),
                    color = warningColor,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        onUpdateSettings(settings.copy(mcpServerUrls = mcpUrlsDraft.trim()))
                        Toast.makeText(ctx, engineSavedMsg, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        if (mcpDirty) stringResource(R.string.btn_save_changes)
                        else stringResource(R.string.btn_save)
                    )
                }
                val foundFmt = stringResource(R.string.settings_mcp_result)
                val errFmt = stringResource(R.string.settings_mcp_error)
                OutlinedButton(
                    enabled = !isTestingMcp,
                    onClick = {
                        val urls = McpClientManager.parseServerUrls(mcpUrlsDraft)
                        if (urls.isEmpty()) {
                            mcpTestResult = mcpNoUrlsMsg
                            return@OutlinedButton
                        }
                        val executeTest = {
                            onUpdateSettings(settings.copy(mcpServerUrls = mcpUrlsDraft.trim()))
                            isTestingMcp = true
                            mcpTestResult = null
                            scope.launch {
                                val discovered = mutableListOf<String>()
                                var firstError: String? = null
                                urls.forEach { url ->
                                    McpClientManager.listTools(url).fold(
                                        onSuccess = { list -> discovered.addAll(list.map { it.name }) },
                                        onFailure = { e -> if (firstError == null) firstError = e.localizedMessage ?: e.javaClass.simpleName }
                                    )
                                }
                                isTestingMcp = false
                                mcpTestResult = if (discovered.isNotEmpty() || firstError == null) {
                                    String.format(foundFmt, discovered.size, discovered.joinToString(", ").ifBlank { "-" })
                                } else {
                                    String.format(errFmt, firstError.orEmpty())
                                }
                            }
                            Unit
                        }
                        val remoteUrls = urls.filter { !isLoopbackServerUrl(it) }
                        if (remoteUrls.isEmpty()) {
                            executeTest()
                        } else {
                            onRequestMcpWarning(remoteUrls.joinToString(", "), executeTest)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(if (isTestingMcp) R.string.settings_mcp_testing else R.string.settings_mcp_test))
                }
            }
            mcpTestResult?.let { msg ->
                HorizontalDivider(color = dividerColor)
                Text(
                    text = msg,
                    color = if (msg == mcpNoUrlsMsg) warningColor else onSurface,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
internal fun AssistantSettingsSubmenu(
    settings: AgentSettings,
    macrosCount: Int,
    wakeWordEnabled: Boolean,
    onUpdateSettings: (AgentSettings) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onManageMacros: () -> Unit,
    onOpenAssistantSettings: () -> Unit = {}
) {
    val palette = LocalKairoPalette.current
    val cardShape = kairoCornerShape(palette.cornerDp.dp)

    Surface(
        color = palette.surface,
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .oneUiSurfaceRim(palette.cornerDp.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppLanguagePickerRow(
                selectedAppLang = settings.appLanguage,
                selectedModelLang = settings.preferredLanguage,
                onSelectAppAndModelLang = { appLang, modelLang ->
                    onUpdateSettings(settings.copy(appLanguage = appLang, preferredLanguage = modelLang))
                },
                accentColor = palette.accent
            )
            OutlinedButton(onClick = onManageMacros, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.accent)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.macros_settings_btn, macrosCount), color = palette.accent)
            }
            OutlinedButton(onClick = onOpenAssistantSettings, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.accent)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.btn_set_digital_assistant), color = palette.accent)
            }
        }
    }

    Text(
        text = stringResource(R.string.settings_section_agent),
        color = palette.accent,
        style = MaterialTheme.typography.labelLarge
    )

    SettingsToggleRow(
        title = stringResource(R.string.multi_agent_title),
        subtitle = stringResource(R.string.multi_agent_subtitle),
        checked = settings.multiAgentEnabled,
        onCheckedChange = { onUpdateSettings(settings.copy(multiAgentEnabled = it)) }
    )
    SettingsToggleRow(
        title = stringResource(R.string.setting_wake_word_title),
        subtitle = stringResource(R.string.setting_wake_word_sub),
        checked = wakeWordEnabled,
        onCheckedChange = onToggleWakeWord
    )
    SettingsToggleRow(
        title = stringResource(R.string.setting_nerd_stats_title),
        subtitle = stringResource(R.string.setting_nerd_stats_sub),
        checked = settings.showNerdStats,
        onCheckedChange = { onUpdateSettings(settings.copy(showNerdStats = it)) }
    )
    SettingsToggleRow(
        title = stringResource(R.string.setting_typing_haptics_title),
        subtitle = stringResource(R.string.setting_typing_haptics_sub),
        checked = settings.typingHapticsEnabled,
        onCheckedChange = { onUpdateSettings(settings.copy(typingHapticsEnabled = it)) }
    )
    SettingsToggleRow(
        title = stringResource(R.string.setting_mini_mode_title),
        subtitle = stringResource(R.string.setting_mini_mode_sub),
        checked = settings.miniModeOverlay,
        onCheckedChange = { onUpdateSettings(settings.copy(miniModeOverlay = it)) }
    )
    SettingsToggleRow(
        title = stringResource(R.string.setting_root_title),
        subtitle = stringResource(R.string.setting_root_sub),
        checked = settings.rootPowerMode,
        onCheckedChange = { onUpdateSettings(settings.copy(rootPowerMode = it)) }
    )
}

@Composable
internal fun CustomizationSettingsSubmenu(
    settings: AgentSettings,
    onUpdateSettings: (AgentSettings) -> Unit
) {
    AppIconPickerCard(
        selectedMode = settings.appIconMode,
        appLanguage = settings.appLanguage,
        adaptInAppIcon = settings.adaptInAppIcon,
        christmasSnowOverlay = settings.christmasSnowOverlay,
        onSelectMode = { mode -> onUpdateSettings(settings.copy(appIconMode = mode)) },
        onToggleAdaptInApp = { adapt -> onUpdateSettings(settings.copy(adaptInAppIcon = adapt)) },
        onToggleChristmasSnow = { snow -> onUpdateSettings(settings.copy(christmasSnowOverlay = snow)) }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppIconPickerCard(
    selectedMode: com.kairo.agent.data.AppIconMode,
    appLanguage: String,
    adaptInAppIcon: Boolean,
    christmasSnowOverlay: Boolean,
    onSelectMode: (com.kairo.agent.data.AppIconMode) -> Unit,
    onToggleAdaptInApp: (Boolean) -> Unit,
    onToggleChristmasSnow: (Boolean) -> Unit
) {
    val ctx = LocalContext.current
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val cardShape = kairoCornerShape(palette.cornerDp.dp)
    var showRestartDialog by remember { mutableStateOf(false) }

    if (showRestartDialog) {
        com.kairo.agent.ui.components.KairoAlertDialog(
            onDismissRequest = { showRestartDialog = false },
            containerColor = palette.surface,
            titleContentColor = onSurface,
            textContentColor = onSurfaceVariant,
            title = { Text(stringResource(R.string.app_icon_restart_title), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.app_icon_restart_body)) },
            confirmButton = {
                Button(onClick = {
                    showRestartDialog = false
                    val restart = Intent(ctx, com.kairo.agent.MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                    runCatching { ctx.startActivity(restart) }
                    (ctx as? android.app.Activity)?.finishAffinity()
                }) {
                    Text(stringResource(R.string.app_icon_restart_now))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestartDialog = false }) {
                    Text(stringResource(R.string.ok_btn), color = onSurfaceVariant)
                }
            }
        )
    }

    val effectiveAuto = remember(appLanguage) {
        val cal = java.util.Calendar.getInstance()
        com.kairo.agent.data.AppIconManager.resolveEffectiveVariant(
            mode = com.kairo.agent.data.AppIconMode.AUTO,
            month = cal.get(java.util.Calendar.MONTH) + 1,
            dayOfMonth = cal.get(java.util.Calendar.DAY_OF_MONTH),
            appLanguage = appLanguage
        )
    }

    val isDutch = remember(appLanguage) {
        appLanguage.startsWith("nl", ignoreCase = true) ||
            java.util.Locale.getDefault().language.startsWith("nl", ignoreCase = true)
    }

    val options = buildList {
        add(com.kairo.agent.data.AppIconMode.AUTO to stringResource(R.string.app_icon_auto))
        add(com.kairo.agent.data.AppIconMode.DEFAULT to stringResource(R.string.app_icon_default))
        add(com.kairo.agent.data.AppIconMode.MATERIAL_YOU to stringResource(R.string.app_icon_material_you))
        add(com.kairo.agent.data.AppIconMode.DUTCH_FLAG to stringResource(R.string.app_icon_dutch_flag))
        add(com.kairo.agent.data.AppIconMode.GOLD to stringResource(R.string.app_icon_gold))
        if (isDutch) {
            add(com.kairo.agent.data.AppIconMode.SINTERKLAAS to stringResource(R.string.app_icon_sinterklaas))
        }
        add(com.kairo.agent.data.AppIconMode.CHRISTMAS to stringResource(R.string.app_icon_christmas))
        add(com.kairo.agent.data.AppIconMode.NEW_YEAR to stringResource(R.string.app_icon_new_year))
        add(com.kairo.agent.data.AppIconMode.HALLOWEEN to stringResource(R.string.app_icon_halloween))
    }
    Surface(
        color = palette.surface,
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .oneUiSurfaceRim(palette.cornerDp.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.app_icon_title),
                color = palette.accent,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.app_icon_sub),
                color = onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { (mode, label) ->
                    val previewMode = if (mode == com.kairo.agent.data.AppIconMode.AUTO) effectiveAuto else mode
                    val (bgRes, fgRes) = iconPreviewDrawables(previewMode)
                    val isSelected = selectedMode == mode
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            if (mode != selectedMode) {
                                onSelectMode(mode)
                                showRestartDialog = true
                            }
                        },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                androidx.compose.foundation.Image(
                                    painter = androidx.compose.ui.res.painterResource(bgRes),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize()
                                )
                                androidx.compose.foundation.Image(
                                    painter = androidx.compose.ui.res.painterResource(fgRes),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        },
                        label = {
                            Text(
                                text = label,
                                color = if (isSelected) palette.accent else onSurface,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    )
                }
            }
            SettingsToggleRow(
                title = stringResource(R.string.app_icon_adapt_title),
                subtitle = stringResource(R.string.app_icon_adapt_sub),
                checked = adaptInAppIcon,
                onCheckedChange = onToggleAdaptInApp,
                inCard = false
            )
            SettingsToggleRow(
                title = stringResource(R.string.christmas_snow_title),
                subtitle = stringResource(R.string.christmas_snow_sub),
                checked = christmasSnowOverlay,
                onCheckedChange = onToggleChristmasSnow,
                inCard = false
            )
        }
    }
}

private fun iconPreviewDrawables(mode: com.kairo.agent.data.AppIconMode): Pair<Int, Int> = when (mode) {
    com.kairo.agent.data.AppIconMode.SINTERKLAAS ->
        R.drawable.ic_launcher_sinterklaas_bg to R.drawable.ic_launcher_sinterklaas_fg
    com.kairo.agent.data.AppIconMode.CHRISTMAS ->
        R.drawable.ic_launcher_christmas_bg to R.drawable.ic_launcher_christmas_fg
    com.kairo.agent.data.AppIconMode.NEW_YEAR ->
        R.drawable.ic_launcher_new_year_bg to R.drawable.ic_launcher_new_year_fg
    com.kairo.agent.data.AppIconMode.HALLOWEEN ->
        R.drawable.ic_launcher_halloween_bg to R.drawable.ic_launcher_halloween_fg
    com.kairo.agent.data.AppIconMode.MATERIAL_YOU ->
        R.drawable.ic_launcher_material_you_bg to R.drawable.ic_launcher_material_you_fg
    com.kairo.agent.data.AppIconMode.DUTCH_FLAG ->
        R.drawable.ic_launcher_dutch_flag_bg to R.drawable.ic_launcher_dutch_flag_fg
    com.kairo.agent.data.AppIconMode.GOLD ->
        R.drawable.ic_launcher_gold_bg to R.drawable.ic_launcher_gold_fg
    else ->
        R.drawable.ic_launcher_background to R.drawable.ic_launcher_foreground
}

@Composable
internal fun DataPermissionsSubmenu(
    memoriesCount: Int,
    suppressedWarningsCount: Int,
    autoDismissWarnings: Boolean = false,
    onToggleAutoDismissWarnings: (Boolean) -> Unit = {},
    onRestoreWarnings: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenConnections: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val ctx = LocalContext.current
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val successColor = Color(0xFF81C995)
    val cardShape = kairoCornerShape(palette.cornerDp.dp)
    val warningsRestoredMsg = stringResource(R.string.warnings_restored_toast)
    var showConfirmAutoDismiss by remember { mutableStateOf(false) }
    if (showConfirmAutoDismiss) {
        com.kairo.agent.ui.components.AutoDismissConfirmDialog(
            onConfirm = {
                showConfirmAutoDismiss = false
                onToggleAutoDismissWarnings(true)
            },
            onDismiss = { showConfirmAutoDismiss = false }
        )
    }

    Surface(
        color = palette.surface,
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .oneUiSurfaceRim(palette.cornerDp.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(kairoCornerShape(12.dp))
                    .background(palette.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Policy, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.settings_privacy_local_card_title),
                    color = onSurface,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.settings_privacy_local_card_body),
                    color = onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    Surface(
        color = palette.surface,
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .oneUiSurfaceRim(palette.cornerDp.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.settings_section_data),
                color = palette.accent,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onOpenMemory, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.memory_label, memoriesCount), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(onClick = onOpenConnections, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.connections_label), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            OutlinedButton(onClick = onOpenAbout, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.accent)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_about_privacy), color = palette.accent)
            }
        }
    }

    SettingsToggleRow(
        title = stringResource(R.string.auto_dismiss_warnings_title),
        subtitle = stringResource(R.string.auto_dismiss_warnings_sub),
        checked = autoDismissWarnings,
        onCheckedChange = { enable ->
            if (enable) {
                showConfirmAutoDismiss = true
            } else {
                onToggleAutoDismissWarnings(false)
            }
        }
    )

    Surface(
        color = palette.surface,
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .oneUiSurfaceRim(palette.cornerDp.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.settings_warnings_card_title),
                color = palette.accent,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (suppressedWarningsCount == 0) {
                    stringResource(R.string.settings_warnings_active)
                } else {
                    stringResource(R.string.settings_warnings_muted_fmt, suppressedWarningsCount)
                },
                color = if (suppressedWarningsCount == 0) successColor else onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            if (suppressedWarningsCount > 0) {
                FilledTonalButton(
                    onClick = {
                        onRestoreWarnings()
                        Toast.makeText(ctx, warningsRestoredMsg, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.settings_warnings_restore_btn))
                }
            }
        }
    }
}

@Composable
internal fun RemoteAutomationSubmenu(
    settings: AgentSettings,
    onUpdateSettings: (AgentSettings) -> Unit
) {
    val ctx = LocalContext.current
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val successColor = Color(0xFF81C995)
    val cardShape = kairoCornerShape(palette.cornerDp.dp)
    val urlCopiedMsg = stringResource(R.string.url_copied_toast)
    var tlsFingerprint by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(settings.remoteControlEnabled) {
        tlsFingerprint = if (settings.remoteControlEnabled) {
            withContext(Dispatchers.IO) { KairoRemoteServer.certificateFingerprint() }
        } else {
            null
        }
    }

    Surface(
        color = palette.surface,
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .oneUiSurfaceRim(palette.cornerDp.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.remote_web_title),
                color = palette.accent,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            SettingsToggleRow(
                title = stringResource(R.string.remote_web_title),
                subtitle = stringResource(R.string.remote_web_sub),
                checked = settings.remoteControlEnabled,
                onCheckedChange = { enabled ->
                    val updated = if (enabled) {
                        AgentSettingsStore(ctx).ensureRemoteControlCredential().copy(remoteControlEnabled = true)
                    } else {
                        settings.copy(remoteControlEnabled = false)
                    }
                    onUpdateSettings(updated)
                    KairoRemoteService.syncWithSettings(ctx, enabled)
                },
                inCard = false
            )
            if (settings.remoteControlEnabled) {
                val remoteUrl = KairoRemoteServer.buildLocalUrl(settings.remoteControlPort)
                val credentialCopiedMsg = stringResource(R.string.remote_credential_copied)
                Surface(color = palette.bg, shape = kairoCornerShape(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.remote_url_label), color = onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            Text(remoteUrl, color = palette.accent, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(onClick = {
                            copyTextToClipboard(ctx, "Kairo Remote URL", remoteUrl, urlCopiedMsg)
                        }) {
                            Text(stringResource(R.string.btn_copy))
                        }
                    }
                }
                Surface(color = palette.bg, shape = kairoCornerShape(12.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.remote_pin_label), color = onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                Text(
                                    text = settings.remoteControlPin.ifBlank { stringResource(R.string.remote_pin_placeholder) },
                                    color = onSurface,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (settings.remoteControlPin.isNotBlank()) {
                                TextButton(onClick = {
                                    copyTextToClipboard(ctx, "Kairo Remote Credential", settings.remoteControlPin, credentialCopiedMsg)
                                }) {
                                    Text(stringResource(R.string.btn_copy))
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val regenerated = AgentSettingsStore(ctx).regenerateRemoteControlCredential()
                                onUpdateSettings(regenerated)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.remote_credential_regenerate))
                        }
                    }
                }
                tlsFingerprint?.let { fingerprint ->
                    Text(
                        text = stringResource(R.string.remote_tls_fingerprint_label),
                        color = onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        text = fingerprint,
                        color = onSurface,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = stringResource(R.string.remote_tls_verify_help),
                        color = onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }

    Surface(
        color = palette.surface,
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .oneUiSurfaceRim(palette.cornerDp.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val accEnabled = KairoAccessibilityService.isEnabled()
            Text(
                text = stringResource(R.string.remote_accessibility_title),
                color = palette.accent,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(if (accEnabled) R.string.remote_accessibility_enabled else R.string.remote_accessibility_disabled),
                color = if (accEnabled) successColor else onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(
                onClick = {
                    runCatching {
                        ctx.startActivity(
                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.remote_accessibility_btn))
            }
        }
    }
}

@Composable
internal fun PluginsSettingsSubmenu(
    plugins: List<KairoPlugin>,
    pluginRevision: Int,
    pluginUpdates: Map<String, PluginUpdateInfo>,
    autoCheckPluginUpdates: Boolean,
    isCheckingPluginUpdates: Boolean,
    pluginUpdateStatusMsg: String?,
    downloadingPluginPkg: String?,
    onToggleAutoCheckPluginUpdates: (Boolean) -> Unit,
    onCheckPluginUpdates: () -> Unit,
    onTogglePlugin: (KairoPlugin, Boolean) -> Unit,
    onOpenPluginConfigure: (KairoPlugin) -> Unit,
    onOpenPluginRelease: (PluginUpdateInfo) -> Unit,
    onDownloadPluginUpdate: (KairoPlugin, PluginUpdateInfo) -> Unit,
    onTogglePluginScope: (KairoPlugin, PluginScope, Boolean) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val ctx = LocalContext.current
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    val successColor = Color(0xFF81C995)
    val warningColor = Color(0xFFFFB74D)
    val cardShape = kairoCornerShape(palette.cornerDp.dp)
    val activeThemePackage = LocalActiveThemePackage.current

    Surface(
        color = palette.surface,
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .oneUiSurfaceRim(palette.cornerDp.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.plugins_section_title),
                    color = palette.accent,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (plugins.isNotEmpty()) {
                    TextButton(
                        enabled = !isCheckingPluginUpdates,
                        onClick = onCheckPluginUpdates
                    ) {
                        if (isCheckingPluginUpdates) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            if (isCheckingPluginUpdates) stringResource(R.string.plugin_checking_updates)
                            else stringResource(R.string.plugin_check_updates),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
            SettingsToggleRow(
                title = stringResource(R.string.plugin_auto_check_title),
                subtitle = stringResource(R.string.plugin_auto_check_sub),
                checked = autoCheckPluginUpdates,
                onCheckedChange = onToggleAutoCheckPluginUpdates,
                inCard = false
            )
            if (pluginUpdates.isNotEmpty()) {
                Surface(
                    color = successColor.copy(alpha = 0.14f),
                    shape = kairoCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NewReleases,
                            contentDescription = null,
                            tint = successColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.plugin_updates_banner_fmt, pluginUpdates.size),
                            color = successColor,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                pluginUpdateStatusMsg?.let { msg ->
                    Text(msg, color = successColor, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (plugins.isEmpty()) {
                Text(
                    stringResource(R.string.plugins_empty),
                    color = onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                val grouped = listOf(
                    PluginCategory.THEME to stringResource(R.string.plugin_cat_themes),
                    PluginCategory.LANGUAGE_PACK to stringResource(R.string.plugin_cat_language_packs),
                    PluginCategory.ADDON to stringResource(R.string.plugin_cat_addons)
                )
                grouped.forEach { (category, categoryTitle) ->
                    val items = plugins.filter { it.category == category }
                    if (items.isNotEmpty()) {
                        HorizontalDivider(color = dividerColor)
                        Text(
                            text = "$categoryTitle (${items.size})",
                            color = onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        items.forEachIndexed { idx, plugin ->
                            val otherPluginEnabled = remember(plugin.packageName, pluginRevision) {
                                PluginManager.isPluginEnabled(ctx, plugin)
                            }
                            val isEnabled = if (plugin.category == PluginCategory.THEME) {
                                activeThemePackage == plugin.packageName
                            } else {
                                otherPluginEnabled
                            }
                            val missingScopes = remember(plugin.packageName, pluginRevision) {
                                PluginManager.getMissingScopes(ctx, plugin)
                            }
                            val canConfigure = remember(plugin.packageName, pluginRevision) {
                                plugin.supportsInlineSettings || PluginManager.resolveConfigureIntent(ctx, plugin) != null
                            }
                            val updateInfo = pluginUpdates[plugin.packageName]
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            "${plugin.name} (v${plugin.versionName})",
                                            color = onSurface,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(plugin.description, color = onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(top = 4.dp)
                                        ) {
                                            if (plugin.isOfficialSigned) {
                                                Text(
                                                    stringResource(R.string.plugin_badge_official),
                                                    color = successColor,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            } else if (plugin.isOpenSource) {
                                                Text(
                                                    stringResource(R.string.plugin_badge_open_source),
                                                    color = palette.accent,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            } else if (plugin.requiresNonOpenSourceWarning) {
                                                Text(
                                                    stringResource(R.string.plugin_badge_closed_warning),
                                                    color = warningColor,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                            plugin.sourceUrl?.let { srcUrl ->
                                                Text(
                                                    text = stringResource(R.string.plugin_source_code_link),
                                                    color = palette.accent,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.clickable { onOpenUrl(srcUrl) }
                                                )
                                            }
                                        }
                                    }
                                    Switch(
                                        label = plugin.name,
                                        checked = isEnabled,
                                        onCheckedChange = { checked -> onTogglePlugin(plugin, checked) }
                                    )
                                }
                                if (canConfigure) {
                                    OutlinedButton(
                                        onClick = { onOpenPluginConfigure(plugin) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accent)
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.plugin_open_configure_btn), color = palette.accent)
                                    }
                                }
                                if (plugin.category == PluginCategory.ADDON && isEnabled && (plugin.tools.isNotEmpty() || plugin.requestedScopes.isNotEmpty())) {
                                    Surface(color = palette.bg, shape = kairoCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (plugin.tools.isNotEmpty()) {
                                                Text(
                                                    text = stringResource(R.string.plugin_tools_fmt, plugin.tools.joinToString(", ") { "/${it.name}" }),
                                                    color = palette.accent,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                            if (missingScopes.isNotEmpty()) {
                                                Text(
                                                    text = stringResource(R.string.plugin_missing_scopes_hint),
                                                    color = warningColor,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                            if (plugin.requestedScopes.isNotEmpty()) {
                                                Text(
                                                    text = stringResource(R.string.plugin_permissions_header),
                                                    color = onSurfaceVariant,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                                plugin.requestedScopes.forEach { scopeItem ->
                                                    val granted = remember(plugin.packageName, scopeItem, pluginRevision) {
                                                        PluginManager.isPluginScopeGranted(ctx, plugin, scopeItem)
                                                    }
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clickable { onTogglePluginScope(plugin, scopeItem, !granted) }
                                                            .padding(vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = scopeItem.label,
                                                            color = onSurface,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                                        )
                                                        Switch(
                                                            checked = granted,
                                                            onCheckedChange = { next -> onTogglePluginScope(plugin, scopeItem, next) },
                                                            label = scopeItem.label
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (updateInfo != null) {
                                    Surface(
                                        color = palette.bg,
                                        shape = kairoCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                stringResource(R.string.plugin_update_available, updateInfo.latestVersion),
                                                color = successColor,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            val canDirectDownload = AppEdition.allowInAppApkDownload && !updateInfo.apkUrl.isNullOrBlank()
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                if (canDirectDownload) {
                                                    FilledTonalButton(
                                                        enabled = downloadingPluginPkg != plugin.packageName,
                                                        onClick = { onDownloadPluginUpdate(plugin, updateInfo) },
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(
                                                            if (downloadingPluginPkg == plugin.packageName) "..."
                                                            else stringResource(R.string.plugin_update_btn)
                                                        )
                                                    }
                                                    OutlinedButton(
                                                        onClick = { onOpenPluginRelease(updateInfo) },
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accent)
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(stringResource(R.string.plugin_update_github_short_btn), color = palette.accent)
                                                    }
                                                } else {
                                                    FilledTonalButton(
                                                        onClick = { onOpenPluginRelease(updateInfo) },
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(stringResource(R.string.plugin_update_github_btn))
                                                    }
                                                    if (canConfigure) {
                                                        OutlinedButton(
                                                            onClick = { onOpenPluginConfigure(plugin) },
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Text(stringResource(R.string.plugin_open_plugin_btn), color = palette.accent)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (idx < items.lastIndex) {
                                HorizontalDivider(color = dividerColor.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun UpdatesAboutSubmenu(
    state: GemmAHomeState,
    onUpdateSettings: (AgentSettings) -> Unit,
    onRequestStartupUpdatesWarning: (() -> Unit) -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenReleaseNotes: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onReplayTour: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onRerunSetup: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val ctx = LocalContext.current
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val successColor = Color(0xFF81C995)
    val cardShape = kairoCornerShape(palette.cornerDp.dp)
    var debugTapCount by remember { mutableIntStateOf(0) }
    val appVersionLabel = remember(ctx) {
        runCatching {
            val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            "v${info.versionName ?: "1.6.1"} (${androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info)})"
        }.getOrDefault("v1.6.1")
    }

    Surface(
        color = palette.surface,
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .oneUiSurfaceRim(palette.cornerDp.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.updates_card_title), color = palette.accent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onCheckUpdates, enabled = !state.isCheckingUpdates) {
                    if (state.isCheckingUpdates) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.check_now), color = palette.accent)
                }
            }
            SettingsToggleRow(
                title = stringResource(R.string.check_updates_startup_title),
                subtitle = stringResource(R.string.check_updates_startup_sub),
                checked = state.settings.checkUpdatesOnStartup,
                onCheckedChange = { enable ->
                    if (enable) {
                        onRequestStartupUpdatesWarning {
                            onUpdateSettings(state.settings.copy(checkUpdatesOnStartup = true))
                        }
                    } else {
                        onUpdateSettings(state.settings.copy(checkUpdatesOnStartup = false))
                    }
                },
                inCard = false
            )
            when (val upd = state.updateStatus) {
                is UpdateCheckResult.UpdateAvailable -> {
                    Text(stringResource(R.string.update_available_label, upd.latestVersion.removePrefix("v").removePrefix("V")), color = successColor, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onCheckUpdates, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.download_update))
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    Text(stringResource(R.string.up_to_date_label, upd.currentVersion), color = onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                is UpdateCheckResult.Unavailable -> {
                    Text(upd.reason, color = onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                null -> {
                    Text(stringResource(R.string.tap_check_updates), color = onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            OutlinedButton(onClick = onOpenReleaseNotes, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.NewReleases, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.release_notes))
            }
        }
    }

    Surface(
        color = palette.surface,
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .oneUiSurfaceRim(palette.cornerDp.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.settings_setup_card_title),
                color = palette.accent,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            OutlinedButton(onClick = onOpenAbout, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.accent)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_about_privacy), color = palette.accent)
            }
            OutlinedButton(
                onClick = { onOpenUrl("https://paypal.me/damanmikey") },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.FavoriteBorder, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.accent)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.support_paypal), color = palette.accent)
            }
            Text(
                text = "Kairo $appVersionLabel",
                style = MaterialTheme.typography.labelSmall,
                color = onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(kairoCornerShape(8.dp))
                    .clickable {
                        val next = debugTapCount + 1
                        if (next >= 10) {
                            debugTapCount = 0
                            runCatching { ctx.startActivity(Intent(ctx, com.kairo.agent.DebugMainActivity::class.java)) }
                        } else {
                            debugTapCount = next
                            if (next >= 5) {
                                Toast.makeText(ctx, "${10 - next} taps to open DebugMainActivity", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    .padding(vertical = 4.dp)
            )
        }
    }

    Text(
        text = stringResource(R.string.proudly_made_nl),
        style = MaterialTheme.typography.labelSmall,
        color = palette.accent
    )
    Text(
        text = stringResource(R.string.credits_twidget),
        style = MaterialTheme.typography.labelSmall,
        color = onSurfaceVariant
    )
}

@Composable
internal fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    inCard: Boolean = true
) {
    val palette = LocalKairoPalette.current
    val haptics = LocalHapticFeedback.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val toggleChecked: (Boolean) -> Unit = { next ->
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onCheckedChange(next)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (inCard && LocalSesl9Enabled.current) {
                    val cardShape = kairoCornerShape(palette.cornerDp.dp)
                    Modifier
                        .clip(cardShape)
                        .background(palette.surface, cardShape)
                        .oneUiSurfaceRim(palette.cornerDp.dp)
                        .clickable { toggleChecked(!checked) }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                } else if (inCard) {
                    Modifier
                        .clip(kairoCornerShape(18.dp))
                        .background(palette.surface, kairoCornerShape(18.dp))
                        .clickable { toggleChecked(!checked) }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                } else {
                    Modifier
                        .clip(kairoCornerShape(14.dp))
                        .clickable { toggleChecked(!checked) }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                }
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, color = onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = toggleChecked, label = title)
    }
}

@Composable
internal fun PluginInlineSettingsSubmenu(
    plugin: KairoPlugin,
    onOpenStandalone: () -> Unit
) {
    val ctx = LocalContext.current
    val palette = LocalKairoPalette.current
    val scope = rememberCoroutineScope()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    var refreshNonce by remember(plugin.packageName) { mutableIntStateOf(0) }
    var isLoading by remember(plugin.packageName) { mutableStateOf(true) }
    var items by remember(plugin.packageName) { mutableStateOf<List<PluginSettingItem>>(emptyList()) }
    var loadError by remember(plugin.packageName) { mutableStateOf<String?>(null) }
    var busyKey by remember(plugin.packageName) { mutableStateOf<String?>(null) }

    val hasStandalone = remember(plugin.packageName) {
        PluginManager.resolveConfigureIntent(ctx, plugin) != null
    }

    LifecycleResumeEffect(plugin.packageName) {
        refreshNonce++
        onPauseOrDispose {}
    }

    LaunchedEffect(plugin.packageName, refreshNonce) {
        isLoading = items.isEmpty()
        loadError = null
        val res = PluginToolBridge.fetchPluginSettings(ctx, plugin)
        if (res.success) {
            items = res.items
        } else {
            loadError = res.summary.ifBlank { "Unable to connect to plugin" }
        }
        isLoading = false
    }

    Text(
        text = "${plugin.name} • v${plugin.versionName}",
        style = MaterialTheme.typography.bodySmall,
        color = onSurfaceVariant
    )

    if (isLoading) {
        Surface(color = palette.surface, shape = kairoCornerShape(palette.cornerDp.dp), modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.plugin_inline_loading), color = onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
    } else if (loadError != null || items.isEmpty()) {
        Surface(color = palette.surface, shape = kairoCornerShape(palette.cornerDp.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = loadError ?: stringResource(R.string.plugin_inline_empty),
                    color = onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    } else {
        items.forEach { item ->
            val runAction: (Boolean) -> Unit = { checked ->
                if (busyKey == null) {
                    busyKey = item.key
                    scope.launch {
                        val res = PluginToolBridge.runPluginSettingAction(ctx, plugin, item.key, checked)
                        if (res.items.isNotEmpty()) {
                            items = res.items
                        }
                        if (!res.openSettingsAction.isNullOrBlank()) {
                            PluginToolBridge.launchAllowlistedPluginSettings(
                                context = ctx,
                                pluginPackage = plugin.packageName,
                                action = res.openSettingsAction,
                                uriString = res.openSettingsUri
                            )
                        }
                        if (res.summary.isNotBlank()) {
                            Toast.makeText(ctx, res.summary, Toast.LENGTH_SHORT).show()
                        }
                        if (!res.success && res.items.isEmpty()) {
                            loadError = res.summary
                        }
                        busyKey = null
                    }
                }
            }

            when (item.type) {
                "toggle" -> {
                    SettingsToggleRow(
                        title = item.title,
                        subtitle = item.subtitle,
                        checked = item.checked,
                        onCheckedChange = { next -> runAction(next) }
                    )
                }
                "action" -> {
                    Surface(
                        color = palette.surface,
                        shape = kairoCornerShape(palette.cornerDp.dp),
                        modifier = Modifier.fillMaxWidth().oneUiSurfaceRim(palette.cornerDp.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = busyKey == null) { runAction(true) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(item.title, color = onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                if (item.subtitle.isNotBlank()) {
                                    Text(item.subtitle, color = onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (busyKey == item.key) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                FilledTonalButton(onClick = { runAction(true) }) {
                                    Text(stringResource(R.string.plugin_inline_run))
                                }
                            }
                        }
                    }
                }
                else -> {
                    Surface(
                        color = palette.surface,
                        shape = kairoCornerShape(palette.cornerDp.dp),
                        modifier = Modifier.fillMaxWidth().oneUiSurfaceRim(palette.cornerDp.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(item.title, color = onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            if (item.subtitle.isNotBlank()) {
                                Text(item.subtitle, color = onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    if (hasStandalone) {
        OutlinedButton(
            onClick = onOpenStandalone,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accent)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.plugin_inline_open_standalone), color = palette.accent)
        }
    }
}
