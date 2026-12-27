package com.kairo.agent.ui.main

import android.content.Intent
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DrawerDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kairo.agent.AboutActivity
import com.kairo.agent.R
import com.kairo.agent.data.ChatRecord
import com.kairo.agent.data.ExportFormat
import com.kairo.agent.ui.components.KairoIcon as Icon
import com.kairo.agent.ui.components.KairoSurface as Surface
import com.kairo.agent.ui.components.KairoSwitch as Switch
import com.kairo.agent.ui.components.OneUiSearchField
import com.kairo.agent.ui.components.kairoCornerShape
import com.kairo.agent.ui.theme.LocalKairoPalette
import com.kairo.agent.ui.theme.LocalSesl9Enabled
import com.kairo.agent.ui.theme.oneUiSurfaceRim

@Composable
internal fun MainDrawerContent(
    state: GemmAHomeState,
    wakeWordEnabled: Boolean,
    drawerScrollState: androidx.compose.foundation.ScrollState,
    isDrawerOpen: Boolean = true,
    onCloseDrawer: () -> Unit,
    onNewChat: () -> Unit,
    onNewIncognitoChat: () -> Unit,
    onOpenReleaseNotes: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onRequestClearAllChats: () -> Unit,
    onSelectChat: (ChatRecord) -> Unit,
    onRequestDeleteChat: (ChatRecord) -> Unit,
    onExportActiveChat: (ExportFormat) -> Unit = {},
    onExportSavedChat: (ChatRecord, ExportFormat) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalKairoPalette.current
    val oneUi = LocalSesl9Enabled.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    var showDrawerSearch by remember { mutableStateOf(false) }
    var drawerSearchQuery by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(showDrawerSearch) {
        if (showDrawerSearch) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }
    LaunchedEffect(isDrawerOpen) {
        if (!isDrawerOpen) {
            showDrawerSearch = false
            drawerSearchQuery = ""
        }
    }

    ModalDrawerSheet(
        drawerShape = if (oneUi) RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp) else DrawerDefaults.shape,
        drawerContainerColor = palette.surface,
        drawerContentColor = onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            val isScrolled by remember(drawerScrollState) {
                derivedStateOf { drawerScrollState.value > 0 }
            }
            val headerShape = RoundedCornerShape(26.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (oneUi && isScrolled) {
                            Modifier
                                .padding(bottom = 8.dp)
                                .clip(headerShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f), headerShape)
                                .oneUiSurfaceRim(26.dp)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        } else {
                            Modifier
                        }
                    )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.assistant_title),
                        style = if (oneUi) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium,
                        color = onSurface,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                    Row {
                        IconButton(onClick = {
                            showDrawerSearch = !showDrawerSearch
                            if (!showDrawerSearch) drawerSearchQuery = ""
                        }) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.drawer_search_placeholder), tint = onSurface)
                        }
                        IconButton(onClick = {
                            showDrawerSearch = false
                            drawerSearchQuery = ""
                            onCloseDrawer()
                        }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close_drawer_cd), tint = onSurface)
                        }
                    }
                }

                AnimatedVisibility(visible = showDrawerSearch) {
                    if (oneUi) {
                        OneUiSearchField(
                            value = drawerSearchQuery,
                            onValueChange = { drawerSearchQuery = it },
                            hint = stringResource(R.string.drawer_search_placeholder),
                            modifier = Modifier
                                .padding(top = 6.dp, bottom = 6.dp)
                                .focusRequester(searchFocusRequester)
                        )
                    } else {
                        OutlinedTextField(
                            value = drawerSearchQuery,
                            onValueChange = { drawerSearchQuery = it },
                            placeholder = { Text(stringResource(R.string.drawer_search_placeholder), color = onSurfaceVariant) },
                            trailingIcon = if (drawerSearchQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { drawerSearchQuery = "" }) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = stringResource(R.string.drawer_clear_search_cd),
                                            tint = onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            } else null,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 6.dp)
                                .focusRequester(searchFocusRequester),
                            shape = kairoCornerShape(16.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(drawerScrollState)
            ) {

                Spacer(Modifier.height(6.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val btnShape = if (oneUi) RoundedCornerShape(24.dp) else RoundedCornerShape(50)
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(btnShape)
                            .then(if (oneUi) Modifier.oneUiSurfaceRim(24.dp) else Modifier)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = palette.accent)
                            ) {
                                onNewChat()
                                onCloseDrawer()
                            },
                        shape = btnShape,
                        color = palette.pill
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, tint = onSurface, modifier = Modifier.size(18.dp))
                            Text(stringResource(R.string.new_chat), color = onSurface, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .clip(btnShape)
                            .then(if (oneUi) Modifier.oneUiSurfaceRim(24.dp) else Modifier)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = palette.accent)
                            ) {
                                onNewIncognitoChat()
                                onCloseDrawer()
                            },
                        shape = btnShape,
                        color = Color(0xFF282235)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Policy, contentDescription = stringResource(R.string.incognito_chat_cd), tint = palette.accent, modifier = Modifier.size(18.dp))
                            Text(stringResource(R.string.incognito_chat), color = palette.accent, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                DrawerMenuRow(Icons.Default.NewReleases, stringResource(R.string.drawer_release_notes)) {
                    onCloseDrawer()
                    onOpenReleaseNotes()
                }
                DrawerMenuRow(Icons.Default.AutoAwesome, stringResource(R.string.drawer_about_privacy)) {
                    onCloseDrawer()
                    context.startActivity(Intent(context, AboutActivity::class.java))
                }

                // Styled consistently with DrawerMenuRow (One UI pill card when SESL9 is active)
                val wakeShape = if (oneUi) RoundedCornerShape(24.dp) else kairoCornerShape(12.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (oneUi) Modifier.padding(vertical = 3.dp) else Modifier)
                        .clip(wakeShape)
                        .then(
                            if (oneUi) {
                                Modifier
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, wakeShape)
                                    .oneUiSurfaceRim(24.dp)
                                    .heightIn(min = 52.dp)
                            } else {
                                Modifier
                            }
                        )
                        .clickable { onToggleWakeWord(!wakeWordEnabled) }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Icon(
                            imageVector = Icons.Default.Hearing,
                            contentDescription = null,
                            tint = if (wakeWordEnabled) palette.accent else onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(stringResource(R.string.drawer_wake_word), color = onSurface, style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(checked = wakeWordEnabled, onCheckedChange = onToggleWakeWord)
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

                if (state.activeTurns.isNotEmpty()) {
                    var showActiveExportMenu by remember { mutableStateOf(false) }
                    Box {
                        DrawerMenuRow(
                            icon = Icons.Default.FileDownload,
                            label = stringResource(R.string.export_active_chat_btn),
                            onClick = { showActiveExportMenu = true }
                        )
                        DropdownMenu(
                            expanded = showActiveExportMenu,
                            onDismissRequest = { showActiveExportMenu = false },
                            containerColor = palette.surface
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.export_markdown_fmt), color = onSurface) },
                                onClick = {
                                    showActiveExportMenu = false
                                    onCloseDrawer()
                                    onExportActiveChat(ExportFormat.MARKDOWN)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.export_json_fmt), color = onSurface) },
                                onClick = {
                                    showActiveExportMenu = false
                                    onCloseDrawer()
                                    onExportActiveChat(ExportFormat.JSON)
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.recent_chats), style = MaterialTheme.typography.labelLarge, color = onSurfaceVariant)
                    if (state.recentChats.isNotEmpty()) {
                        TextButton(onClick = onRequestClearAllChats) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = onSurfaceVariant, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.clear), color = onSurfaceVariant)
                        }
                    }
                }

                val filteredChats = remember(state.recentChats, drawerSearchQuery) {
                    if (drawerSearchQuery.isBlank()) state.recentChats
                    else state.recentChats.filter { chat ->
                        chat.prompt.contains(drawerSearchQuery, ignoreCase = true) ||
                            chat.response.contains(drawerSearchQuery, ignoreCase = true) ||
                            chat.turns.any { t ->
                                t.prompt.contains(drawerSearchQuery, ignoreCase = true) ||
                                    t.response.contains(drawerSearchQuery, ignoreCase = true) ||
                                    (t.actionSummary?.contains(drawerSearchQuery, ignoreCase = true) == true)
                            }
                    }
                }

                if (filteredChats.isEmpty()) {
                    Text(
                        text = if (state.recentChats.isEmpty()) stringResource(R.string.drawer_no_chats_yet) else stringResource(R.string.drawer_no_matching_chats),
                        style = MaterialTheme.typography.bodySmall,
                        color = onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                    Spacer(Modifier.height(24.dp))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        filteredChats.forEach { chat ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(kairoCornerShape(12.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = ripple(color = palette.accent)
                                    ) {
                                        onSelectChat(chat)
                                        onCloseDrawer()
                                    }
                                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(chat.prompt, color = onSurface, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (chat.timestampMs > 0L) {
                                        Text(
                                            text = DateUtils.getRelativeTimeSpanString(chat.timestampMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                                            color = onSurfaceVariant,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        onCloseDrawer()
                                        onExportSavedChat(chat, ExportFormat.MARKDOWN)
                                    },
                                    modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp)
                                ) {
                                    Icon(Icons.Default.FileDownload, contentDescription = stringResource(R.string.export_chat_cd), tint = onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onRequestDeleteChat(chat) },
                                    modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.delete_chat_cd), tint = onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(stringResource(R.string.drawer_kairo_by), color = onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(stringResource(R.string.drawer_on_device), color = palette.accent, style = MaterialTheme.typography.labelSmall)
                }
                IconButton(onClick = {
                    onCloseDrawer()
                    onOpenSettings()
                }) {
                    Box {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings_cd), tint = onSurface)
                        if (state.pluginUpdates.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF81C995))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerMenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val palette = LocalKairoPalette.current
    val oneUi = LocalSesl9Enabled.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val rowShape = if (oneUi) RoundedCornerShape(24.dp) else kairoCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (oneUi) Modifier.padding(vertical = 3.dp) else Modifier)
            .clip(rowShape)
            .then(
                if (oneUi) {
                    Modifier
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, rowShape)
                        .oneUiSurfaceRim(24.dp)
                        .heightIn(min = 52.dp)
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = palette.accent),
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = onSurface, modifier = Modifier.size(20.dp))
        Text(text = label, color = onSurface, style = MaterialTheme.typography.bodyMedium)
    }
}
