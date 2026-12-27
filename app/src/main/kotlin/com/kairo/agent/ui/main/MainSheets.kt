package com.kairo.agent.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import com.kairo.agent.ui.components.KairoSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.kairo.agent.R
import com.kairo.agent.data.AgentSettings
import com.kairo.agent.data.AiCoreModelProfile
import com.kairo.agent.data.EngineBackendMode
import com.kairo.agent.data.ExportFormat
import com.kairo.agent.engine.ModelAvailability
import com.kairo.agent.service.NotificationCatchUpStore
import com.kairo.agent.ui.components.KairoAlertDialog as AlertDialog
import com.kairo.agent.ui.components.KairoButton as Button
import com.kairo.agent.ui.components.KairoCircularProgressIndicator as CircularProgressIndicator
import com.kairo.agent.ui.components.KairoFilledTonalButton as FilledTonalButton
import com.kairo.agent.ui.components.KairoFilterChip as FilterChip
import com.kairo.agent.ui.components.KairoIcon as Icon
import com.kairo.agent.ui.components.KairoLinearProgressIndicator as LinearProgressIndicator
import com.kairo.agent.ui.components.KairoOutlinedButton as OutlinedButton
import com.kairo.agent.ui.components.KairoSurface as Surface
import com.kairo.agent.ui.components.RichResponseText
import com.kairo.agent.ui.components.kairoCornerShape
import com.kairo.agent.ui.theme.LocalKairoPalette
import com.kairo.agent.update.AppEdition
import com.kairo.agent.update.UpdateChecker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun rememberSheetFractionEffect(
    sheetState: SheetState,
    onFractionChange: (Float) -> Unit
) {
    val travelPx = with(LocalDensity.current) { 420.dp.toPx() }
    LaunchedEffect(sheetState) {
        snapshotFlow {
            runCatching { sheetState.requireOffset() }.getOrNull()
        }.collect { offset ->
            if (offset != null && travelPx > 0f) {
                onFractionChange((1f - (offset / travelPx)).coerceIn(0f, 1f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModelStatusSheet(
    state: GemmAHomeState,
    onUpdateSettings: (AgentSettings) -> Unit,
    onRefreshStatus: () -> Unit,
    onDownloadModel: () -> Unit,
    onWarmupModel: () -> Unit,
    onOpenAssistantSettings: () -> Unit,
    onOpenEngineSettings: () -> Unit,
    onSheetFraction: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val successColor = Color(0xFF81C995)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    rememberSheetFractionEffect(sheetState, onSheetFraction)

    ModalBottomSheet(
        sheetState = sheetState,
        onDismissRequest = {
            onSheetFraction(0f)
            onDismiss()
        },
        containerColor = palette.surface,
        contentColor = onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                val headerTitle = when (state.settings.backendMode) {
                    EngineBackendMode.CLOUD_AI -> "Kairo • Cloud (${state.settings.cloudModelName})"
                    EngineBackendMode.LOCAL_HTTP -> "Kairo • ${state.settings.localModelName}"
                    else -> stringResource(R.string.assistant_subtitle)
                }
                Text(headerTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = onRefreshStatus) { Text(stringResource(R.string.refresh), color = palette.accent) }
            }

            if (state.settings.backendMode == EngineBackendMode.CLOUD_AI) {
                Surface(color = Color(0xFF4A1E24), shape = kairoCornerShape(14.dp)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.cloud_ai_active, state.settings.cloudModelName), color = Color(0xFFF28B82), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.cloud_ai_privacy_warning), color = onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        Button(
                            onClick = { onUpdateSettings(state.settings.copy(backendMode = EngineBackendMode.AUTO)) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.btn_disable_cloud)) }
                    }
                }
            }

            val statusText = when {
                state.settings.backendMode == EngineBackendMode.CLOUD_AI ->
                    stringResource(R.string.model_status_cloud, state.settings.cloudEndpointUrl)
                state.settings.backendMode == EngineBackendMode.LOCAL_HTTP ->
                    stringResource(R.string.model_status_local, state.settings.localEndpointUrl)
                state.settings.bypassCompatibility ->
                    stringResource(R.string.model_status_bypass, state.settings.backendMode.name)
                state.availability == ModelAvailability.CHECKING -> stringResource(R.string.model_status_checking)
                state.availability == ModelAvailability.AVAILABLE -> stringResource(R.string.model_status_available)
                state.availability == ModelAvailability.DOWNLOADABLE -> stringResource(R.string.model_status_downloadable)
                state.availability == ModelAvailability.DOWNLOADING -> stringResource(R.string.model_status_downloading)
                else -> stringResource(R.string.model_status_unavailable)
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.availability == ModelAvailability.CHECKING || state.isWarmingUp) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
                Text(statusText, color = onSurface, style = MaterialTheme.typography.bodyMedium)
            }

            if (state.availability == ModelAvailability.DOWNLOADING && state.totalDownloadBytes > 0L) {
                LinearProgressIndicator(
                    progress = { (state.downloadProgressBytes.toFloat() / state.totalDownloadBytes.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Text(stringResource(R.string.aicore_model_title), color = palette.accent, style = MaterialTheme.typography.labelLarge)
            Surface(
                color = palette.bg,
                shape = kairoCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val selectedProfile = state.settings.aiCoreModelProfile
                    val autoSelected = selectedProfile == AiCoreModelProfile.AUTO
                    val selectedFill = palette.accent.copy(alpha = 0.16f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(kairoCornerShape(12.dp))
                            .background(if (autoSelected) selectedFill else Color.Transparent)
                            .clickable {
                                onUpdateSettings(state.settings.copy(aiCoreModelProfile = AiCoreModelProfile.AUTO))
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.aicore_auto_label), color = onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.aicore_auto_sub), color = onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        if (autoSelected) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        }
                    }

                    state.availableAiCoreModels.forEach { option ->
                        val isSelected = selectedProfile == option.profile
                        val isAvailable = option.availability == ModelAvailability.AVAILABLE
                        val isDownloadable = option.availability == ModelAvailability.DOWNLOADABLE
                        val statusLabel = when (option.availability) {
                            ModelAvailability.AVAILABLE -> stringResource(R.string.model_state_available)
                            ModelAvailability.DOWNLOADABLE -> stringResource(R.string.model_state_downloadable)
                            ModelAvailability.DOWNLOADING -> stringResource(R.string.model_state_downloading)
                            ModelAvailability.CHECKING -> stringResource(R.string.model_state_checking)
                            ModelAvailability.UNAVAILABLE -> stringResource(R.string.model_state_unavailable)
                        }
                        val secondaryDesc = listOfNotNull(option.baseModelName, statusLabel).joinToString(" • ")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(kairoCornerShape(12.dp))
                                .background(if (isSelected) selectedFill else Color.Transparent)
                                .clickable(enabled = isAvailable || isDownloadable || isSelected) {
                                    onUpdateSettings(state.settings.copy(aiCoreModelProfile = option.profile))
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    option.label,
                                    color = if (isAvailable || isDownloadable) onSurface else onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    secondaryDesc,
                                    color = if (isAvailable) successColor else onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isSelected) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            if (state.availability == ModelAvailability.DOWNLOADABLE) {
                Button(onClick = onDownloadModel, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_download_gemma4))
                }
            } else if (state.availability == ModelAvailability.AVAILABLE) {
                FilledTonalButton(onClick = onWarmupModel, enabled = !state.isWarmingUp, modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.isWarmingUp) stringResource(R.string.warming_up) else stringResource(R.string.btn_warmup_gemma4))
                }
            }

            AppLanguagePickerRow(
                selectedAppLang = state.settings.appLanguage,
                selectedModelLang = state.settings.preferredLanguage,
                onSelectAppAndModelLang = { appLang, modelLang ->
                    onUpdateSettings(state.settings.copy(appLanguage = appLang, preferredLanguage = modelLang))
                },
                accentColor = palette.accent
            )

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenEngineSettings()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Settings, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.model_open_engine_settings))
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenAssistantSettings()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Settings, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.btn_set_digital_assistant))
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConnectionsSheet(
    healthConnectGranted: Boolean,
    disabledConnections: Set<String> = emptySet(),
    onToggleConnectionEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onMicClick: () -> Unit,
    onGrantLocation: () -> Unit,
    onGrantContacts: () -> Unit,
    onGrantCall: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onGrantHealthConnect: () -> Unit,
    onSheetFraction: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumeTick++
        onPauseOrDispose {}
    }
    val micGranted = remember(ctx, resumeTick) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val contactsGranted = remember(ctx, resumeTick) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    }
    val locationGranted = remember(ctx, resumeTick) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    val callGranted = remember(ctx, resumeTick) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
    }
    val notifGranted = remember(ctx, resumeTick) {
        runCatching { NotificationCatchUpStore.isAccessGranted(ctx) }.getOrDefault(false)
    }
    val writeSettingsGranted = remember(ctx, resumeTick) {
        runCatching { Settings.System.canWrite(ctx) }.getOrDefault(false)
    }

    var pendingDisclosure by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }
    pendingDisclosure?.let { (title, body, proceed) ->
        AlertDialog(
            onDismissRequest = { pendingDisclosure = null },
            containerColor = palette.surface,
            titleContentColor = onSurface,
            textContentColor = onSurfaceVariant,
            title = { Text(title, fontWeight = FontWeight.SemiBold) },
            text = { Text(body) },
            confirmButton = {
                Button(onClick = {
                    pendingDisclosure = null
                    proceed()
                }) { Text(stringResource(R.string.perm_continue)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDisclosure = null }) { Text(stringResource(R.string.cancel), color = onSurfaceVariant) }
            }
        )
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    rememberSheetFractionEffect(sheetState, onSheetFraction)
    val micDiscTitle = stringResource(R.string.disclosure_mic_title)
    val micDiscBody = stringResource(R.string.disclosure_mic_body)
    val locDiscTitle = stringResource(R.string.disclosure_location_title)
    val locDiscBody = stringResource(R.string.disclosure_location_body)
    val contactsDiscTitle = stringResource(R.string.disclosure_contacts_title)
    val contactsDiscBody = stringResource(R.string.disclosure_contacts_body)
    val callDiscTitle = stringResource(R.string.disclosure_calling_title)
    val callDiscBody = stringResource(R.string.disclosure_calling_body)
    val notifDiscTitle = stringResource(R.string.disclosure_notif_title)
    val notifDiscBody = stringResource(R.string.disclosure_notif_body)
    val healthDiscTitle = stringResource(R.string.disclosure_health_title)
    val healthDiscBody = stringResource(R.string.disclosure_health_body)
    val brightDiscTitle = stringResource(R.string.disclosure_brightness_title)
    val brightDiscBody = stringResource(R.string.disclosure_brightness_body)

    ModalBottomSheet(
        sheetState = sheetState,
        onDismissRequest = {
            onSheetFraction(0f)
            onDismiss()
        },
        containerColor = palette.surface,
        contentColor = onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(stringResource(R.string.connections_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.connections_body), style = MaterialTheme.typography.bodySmall, color = onSurfaceVariant)

            ConnectionPermRow(
                title = stringResource(R.string.conn_perm_microphone),
                subtitle = stringResource(R.string.conn_perm_microphone_sub),
                granted = micGranted,
                enabled = "mic" !in disabledConnections,
                onToggleEnabled = { onToggleConnectionEnabled("mic", it) }
            ) {
                pendingDisclosure = Triple(micDiscTitle, micDiscBody, onMicClick)
            }
            ConnectionPermRow(
                title = stringResource(R.string.conn_perm_location),
                subtitle = stringResource(R.string.conn_perm_location_sub),
                granted = locationGranted,
                enabled = "location" !in disabledConnections,
                onToggleEnabled = { onToggleConnectionEnabled("location", it) }
            ) {
                pendingDisclosure = Triple(locDiscTitle, locDiscBody, onGrantLocation)
            }
            ConnectionPermRow(
                title = stringResource(R.string.conn_perm_contacts),
                subtitle = stringResource(R.string.conn_perm_contacts_sub),
                granted = contactsGranted,
                enabled = "contacts" !in disabledConnections,
                onToggleEnabled = { onToggleConnectionEnabled("contacts", it) }
            ) {
                pendingDisclosure = Triple(contactsDiscTitle, contactsDiscBody, onGrantContacts)
            }
            ConnectionPermRow(
                title = stringResource(R.string.conn_perm_calling),
                subtitle = stringResource(R.string.conn_perm_calling_sub),
                granted = callGranted,
                enabled = "calling" !in disabledConnections,
                onToggleEnabled = { onToggleConnectionEnabled("calling", it) }
            ) {
                pendingDisclosure = Triple(callDiscTitle, callDiscBody, onGrantCall)
            }
            ConnectionPermRow(
                title = stringResource(R.string.conn_perm_notifications),
                subtitle = stringResource(R.string.conn_perm_notifications_sub),
                granted = notifGranted,
                enabled = "notifications" !in disabledConnections,
                onToggleEnabled = { onToggleConnectionEnabled("notifications", it) }
            ) {
                pendingDisclosure = Triple(notifDiscTitle, notifDiscBody, onOpenNotificationAccess)
            }
            ConnectionPermRow(
                title = stringResource(R.string.conn_perm_health),
                subtitle = stringResource(R.string.conn_perm_health_sub),
                granted = healthConnectGranted,
                enabled = "health" !in disabledConnections,
                onToggleEnabled = { onToggleConnectionEnabled("health", it) }
            ) {
                pendingDisclosure = Triple(healthDiscTitle, healthDiscBody, onGrantHealthConnect)
            }
            ConnectionPermRow(
                title = stringResource(R.string.conn_perm_brightness),
                subtitle = stringResource(R.string.conn_perm_brightness_sub),
                granted = writeSettingsGranted,
                enabled = "brightness" !in disabledConnections,
                onToggleEnabled = { onToggleConnectionEnabled("brightness", it) }
            ) {
                pendingDisclosure = Triple(brightDiscTitle, brightDiscBody) {
                    val pkgIntent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                    val fallbackIntent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
                    val target = if (pkgIntent.resolveActivity(ctx.packageManager) != null) pkgIntent else fallbackIntent
                    runCatching { ctx.startActivity(target) }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 4.dp))
            Text(stringResource(R.string.connected_apps_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = palette.accent)
            Text(
                stringResource(R.string.connected_apps_body),
                style = MaterialTheme.typography.bodySmall,
                color = onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ConnectionPermRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    enabled: Boolean = true,
    onToggleEnabled: (Boolean) -> Unit = {},
    onAction: () -> Unit
) {
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val successColor = Color(0xFF81C995)
    Surface(color = palette.pill, shape = kairoCornerShape(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = onSurface)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = onSurfaceVariant)
            }
            if (granted) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (enabled) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = successColor, modifier = Modifier.size(16.dp))
                    } else {
                        Text(stringResource(R.string.conn_disabled), color = onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = onToggleEnabled
                    )
                }
            } else {
                FilledTonalButton(onClick = onAction) { Text(stringResource(R.string.perm_allow)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReleaseNotesSheet(
    state: GemmAHomeState,
    onFetchReleaseNotes: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onSheetFraction: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    var selectedVersionFilter by remember { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    rememberSheetFractionEffect(sheetState, onSheetFraction)

    ModalBottomSheet(
        sheetState = sheetState,
        onDismissRequest = {
            onSheetFraction(0f)
            onDismiss()
        },
        containerColor = palette.surface,
        contentColor = onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val context = LocalContext.current
            val curVersion = remember(context) {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.6.0" }
                    .getOrDefault("1.6.0")
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.release_notes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onFetchReleaseNotes, enabled = !state.isLoadingReleaseNotes) {
                    Text(if (state.isLoadingReleaseNotes) stringResource(R.string.release_notes_loading) else stringResource(R.string.refresh), color = palette.accent)
                }
            }

            if (state.releaseNotes.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedVersionFilter == null,
                        onClick = { selectedVersionFilter = null },
                        label = { Text(stringResource(R.string.release_notes_all_filter)) }
                    )
                    state.releaseNotes.forEach { rel ->
                        FilterChip(
                            selected = selectedVersionFilter == rel.tagName,
                            onClick = { selectedVersionFilter = rel.tagName },
                            label = { Text(rel.tagName) }
                        )
                    }
                }
            }

            if (state.isLoadingReleaseNotes) {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (state.releaseNotesError != null) {
                Text(state.releaseNotesError, style = MaterialTheme.typography.bodySmall, color = onSurfaceVariant)
                OutlinedButton(
                    onClick = { onOpenUrl(UpdateChecker.RELEASES_PAGE_URL) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.btn_open_github_releases)) }
            } else if (state.releaseNotes.isEmpty()) {
                Surface(color = palette.pill, shape = kairoCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.release_notes_bundled_title, curVersion),
                            color = palette.accent,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        RichResponseText(
                            text = stringResource(R.string.whats_new_fallback_body, curVersion),
                            textColor = onSurface
                        )
                    }
                }
                OutlinedButton(onClick = onFetchReleaseNotes, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.release_notes_load_online))
                }
            } else {
                val filteredNotes = if (selectedVersionFilter == null) state.releaseNotes
                else state.releaseNotes.filter { it.tagName == selectedVersionFilter }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredNotes, key = { it.tagName }) { rel ->
                        Surface(color = palette.pill, shape = kairoCornerShape(14.dp)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(rel.title, color = palette.accent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(rel.publishedDate, color = onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                }
                                val bodyToRender = if (selectedVersionFilter != null) {
                                    extractVersionSection(rel.body, selectedVersionFilter!!)
                                } else {
                                    rel.body
                                }
                                if (bodyToRender.isNotBlank()) {
                                    RichResponseText(text = bodyToRender, textColor = onSurface)
                                }
                                if (AppEdition.allowInAppApkDownload && rel.apkUrl != null) {
                                    TextButton(onClick = { onOpenUrl(rel.apkUrl) }) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.btn_download_apk), color = palette.accent)
                                    }
                                } else {
                                    TextButton(onClick = { onOpenUrl(rel.htmlUrl) }) {
                                        Text(stringResource(R.string.btn_open_github_releases), color = palette.accent)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MemorySheet(
    state: GemmAHomeState,
    onAddMemory: (String) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onClearMemories: () -> Unit,
    onExportMemories: (ExportFormat) -> Unit = {},
    onSheetFraction: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    var newMemoryText by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    rememberSheetFractionEffect(sheetState, onSheetFraction)

    var showClearConfirm by remember { mutableStateOf(false) }
    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = palette.surface,
            titleContentColor = onSurface,
            textContentColor = onSurfaceVariant,
            title = { Text(stringResource(R.string.memory_clear_all), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.memory_body)) },
            confirmButton = {
                Button(onClick = {
                    showClearConfirm = false
                    onClearMemories()
                }) { Text(stringResource(R.string.memory_clear_all)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.cancel), color = onSurfaceVariant)
                }
            }
        )
    }

    ModalBottomSheet(
        sheetState = sheetState,
        onDismissRequest = {
            onSheetFraction(0f)
            onDismiss()
        },
        containerColor = palette.surface,
        contentColor = onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.memory_sheet_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (state.memories.isNotEmpty()) {
                    var showExportMenu by remember { mutableStateOf(false) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            IconButton(onClick = { showExportMenu = true }) {
                                Icon(Icons.Default.FileDownload, contentDescription = stringResource(R.string.export_memories_cd), tint = palette.accent, modifier = Modifier.size(20.dp))
                            }
                            DropdownMenu(
                                expanded = showExportMenu,
                                onDismissRequest = { showExportMenu = false },
                                containerColor = palette.surface
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.export_markdown_fmt), color = onSurface) },
                                    onClick = {
                                        showExportMenu = false
                                        onExportMemories(ExportFormat.MARKDOWN)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.export_json_fmt), color = onSurface) },
                                    onClick = {
                                        showExportMenu = false
                                        onExportMemories(ExportFormat.JSON)
                                    }
                                )
                            }
                        }
                        TextButton(onClick = { showClearConfirm = true }) { Text(stringResource(R.string.memory_clear_all), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            Text(stringResource(R.string.memory_body), style = MaterialTheme.typography.bodySmall, color = onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newMemoryText,
                    onValueChange = { newMemoryText = it },
                    enabled = !state.incognitoMode,
                    placeholder = { Text(stringResource(R.string.memory_add_placeholder), color = onSurfaceVariant) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = kairoCornerShape(14.dp)
                )
                FilledTonalButton(enabled = !state.incognitoMode, onClick = {
                    if (newMemoryText.isNotBlank()) {
                        onAddMemory(newMemoryText)
                        newMemoryText = ""
                    }
                }) { Text(stringResource(R.string.memory_save)) }
            }
            if (state.memories.isEmpty()) {
                Text(stringResource(R.string.no_memories_yet), style = MaterialTheme.typography.bodyMedium, color = onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.memories, key = { it.id }) { item ->
                        Surface(color = palette.pill, shape = kairoCornerShape(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(item.fact, color = onSurface, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onDeleteMemory(item.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.delete_memory_cd), tint = onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

internal fun extractVersionSection(body: String, tagName: String): String {
    val normalizedTag = tagName.trim().removePrefix("v")
    val lines = body.lines()
    val startIdx = lines.indexOfFirst { line ->
        val t = line.trim()
        t.startsWith("## ") && (t.contains("v$normalizedTag", ignoreCase = true) || t.contains(normalizedTag, ignoreCase = true))
    }
    if (startIdx == -1) return body
    val endIdx = ((startIdx + 1) until lines.size).firstOrNull { idx ->
        lines[idx].trim().startsWith("## ")
    } ?: lines.size
    return lines.subList(startIdx, endIdx).joinToString("\n").trim()
}
