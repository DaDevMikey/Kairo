package com.kairo.agent.ui.main

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kairo.agent.R
import com.kairo.agent.ui.components.GemmASparkleIcon
import com.kairo.agent.ui.components.KairoAlertDialog as AlertDialog
import com.kairo.agent.ui.components.KairoButton as Button
import com.kairo.agent.ui.components.KairoIcon as Icon
import com.kairo.agent.ui.components.KairoSurface as Surface
import com.kairo.agent.ui.components.ResponseShineSweep
import com.kairo.agent.ui.components.RichResponseText
import com.kairo.agent.ui.components.StarDustParticles
import com.kairo.agent.ui.components.ThinkingDotsIndicator
import com.kairo.agent.ui.components.copyTextToClipboard
import com.kairo.agent.ui.components.kairoCornerShape
import com.kairo.agent.ui.theme.LocalKairoPalette

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun UserPromptBubble(
    turn: ConversationTurn,
    onReusePrompt: () -> Unit = {}
) {
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val promptCopiedMsg = stringResource(R.string.prompt_copied_toast)

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (turn.image != null) {
            val userImageBitmap = remember(turn.image) { turn.image.asImageBitmap() }
            Image(
                bitmap = userImageBitmap,
                contentDescription = stringResource(R.string.uploaded_image_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(140.dp).clip(kairoCornerShape(16.dp))
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onReusePrompt()
                },
                modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp)
            ) {
                Icon(Icons.Default.Replay, contentDescription = stringResource(R.string.reuse_prompt_cd), tint = onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
            IconButton(
                onClick = {
                    copyTextToClipboard(context, "Kairo Prompt", turn.prompt, promptCopiedMsg)
                },
                modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.copy_prompt_cd), tint = onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
            Surface(color = palette.pill, shape = kairoCornerShape(20.dp), modifier = Modifier.widthIn(max = 280.dp)) {
                SelectionContainer {
                    Text(turn.prompt, color = onSurface, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AiResponseCard(
    turn: ConversationTurn,
    sparkleModifier: Modifier = Modifier,
    typingHapticsEnabled: Boolean = true,
    onSpeak: () -> Unit = {},
    onRegenerate: () -> Unit = {},
    onSelectVersion: (Int) -> Unit = {},
    onThinkHarder: () -> Unit = {}
) {
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val successGreen = Color(0xFF81C995)
    val errorRed = MaterialTheme.colorScheme.error
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var pendingReportPreview by remember(turn.id) { mutableStateOf<String?>(null) }

    val responseCopiedMsg = stringResource(R.string.response_copied_toast)
    val reportCopiedMsg = stringResource(R.string.report_copied_toast)
    val reportTitle = stringResource(R.string.menu_report)
    val shareTitle = stringResource(R.string.share_via_kairo)
    val sparkleTipToast = stringResource(R.string.sparkle_tip_toast)

    var showSparkleMenu by remember(turn.id) { mutableStateOf(false) }
    val prefs = remember(context) { context.getSharedPreferences("kairo_settings", Context.MODE_PRIVATE) }
    var showSparkleTip by remember(turn.id) {
        mutableStateOf(!prefs.getBoolean("seen_sparkle_menu_tip", false))
    }
    val dismissTipAndOpenMenu = {
        if (showSparkleTip) {
            showSparkleTip = false
            prefs.edit().putBoolean("seen_sparkle_menu_tip", true).apply()
        }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        showSparkleMenu = true
    }

    pendingReportPreview?.let { reportText ->
        val pkgVersion = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "unknown"
        AlertDialog(
            onDismissRequest = { pendingReportPreview = null },
            containerColor = palette.surface,
            titleContentColor = onSurface,
            textContentColor = onSurfaceVariant,
            icon = { Icon(Icons.Default.Flag, contentDescription = null, tint = errorRed) },
            title = { Text(stringResource(R.string.report_dialog_title), fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.report_dialog_sub), color = onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Surface(
                        color = palette.pill,
                        shape = kairoCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)
                    ) {
                            Text(
                                text = reportText,
                                color = onSurface,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.verticalScroll(rememberScrollState()).padding(10.dp)
                            )
                        }
                        TextButton(
                            onClick = {
                                val mailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                    data = Uri.parse("mailto:")
                                    putExtra(Intent.EXTRA_EMAIL, arrayOf("contact@damanmikey.me"))
                                    putExtra(Intent.EXTRA_SUBJECT, "Kairo AI Response Report (v$pkgVersion)")
                                    putExtra(Intent.EXTRA_TEXT, reportText)
                                }
                                pendingReportPreview = null
                                runCatching { context.startActivity(Intent.createChooser(mailIntent, reportTitle)) }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.report_email_btn), color = palette.accent)
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        copyTextToClipboard(context, "Kairo Report", reportText, reportCopiedMsg)
                        pendingReportPreview = null
                    }) {
                        Text(stringResource(R.string.report_copy_btn))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingReportPreview = null }) {
                        Text(stringResource(R.string.cancel), color = onSurfaceVariant)
                    }
                }
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Box {
                Box(
                    modifier = sparkleModifier
                        .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
                        .clip(CircleShape)
                        .then(
                            if (!turn.isStreaming && turn.response.isNotEmpty()) {
                                Modifier.combinedClickable(
                                    role = Role.Button,
                                    onClickLabel = stringResource(R.string.sparkle_menu_cd),
                                    onClick = { dismissTipAndOpenMenu() },
                                    onLongClick = {
                                        Toast.makeText(context, sparkleTipToast, Toast.LENGTH_SHORT).show()
                                    }
                                )
                            } else {
                                Modifier
                            }
                        )
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GemmASparkleIcon(size = 22.dp, isAnimating = turn.isStreaming)
                }
                DropdownMenu(
                    expanded = showSparkleMenu,
                    onDismissRequest = { showSparkleMenu = false },
                    containerColor = palette.surface
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_copy_response), color = onSurface) },
                        leadingIcon = {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, tint = onSurfaceVariant, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showSparkleMenu = false
                            copyTextToClipboard(context, "Kairo Response", turn.response, responseCopiedMsg)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_read_aloud), color = onSurface) },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = onSurfaceVariant, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showSparkleMenu = false
                            onSpeak()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_share), color = onSurface) },
                        leadingIcon = {
                            Icon(Icons.Default.Share, contentDescription = null, tint = onSurfaceVariant, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showSparkleMenu = false
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, turn.response)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, shareTitle))
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_regenerate), color = onSurface) },
                        leadingIcon = {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = onSurfaceVariant, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showSparkleMenu = false
                            onRegenerate()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.think_harder_cd), color = palette.accent) },
                        leadingIcon = {
                            Icon(Icons.Default.Psychology, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showSparkleMenu = false
                            onThinkHarder()
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DropdownMenuItem(
                        text = { Text(reportTitle, color = errorRed) },
                        leadingIcon = {
                            Icon(Icons.Default.Flag, contentDescription = null, tint = errorRed, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showSparkleMenu = false
                            val pkgVersion = runCatching {
                                context.packageManager.getPackageInfo(context.packageName, 0).versionName
                            }.getOrNull() ?: "unknown"
                            val reportBody = buildString {
                                appendLine("Kairo AI Response Report")
                                appendLine("========================")
                                appendLine("App Version: $pkgVersion")
                                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})")
                                appendLine()
                                appendLine("--- User Prompt ---")
                                appendLine(turn.prompt)
                                appendLine()
                                appendLine("--- AI Response ---")
                                appendLine(turn.response)
                                appendLine()
                                appendLine("--- Notes (optional) ---")
                                appendLine("(Describe what went wrong here)")
                            }
                            pendingReportPreview = reportBody
                        }
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AnimatedVisibility(
                    visible = showSparkleTip && !turn.isStreaming && turn.response.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        color = palette.pill.copy(alpha = 0.9f),
                        shape = kairoCornerShape(10.dp),
                        modifier = Modifier.clickable { dismissTipAndOpenMenu() }
                    ) {
                        Text(
                            text = stringResource(R.string.sparkle_tip_banner),
                            color = palette.accent,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                AnimatedVisibility(
                    visible = turn.actionSummary != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    turn.actionSummary?.let { summary ->
                        Surface(color = palette.pill, shape = kairoCornerShape(12.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (turn.actionSuccess) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (turn.actionSuccess) successGreen else errorRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(summary, color = onSurface, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                val hasThinking = turn.thinkingSteps.isNotEmpty() || turn.thinkingText.isNotBlank()
                if (hasThinking) {
                    var thinkingExpanded by remember(turn.id) { mutableStateOf(false) }
                    Surface(
                        color = palette.pill,
                        shape = kairoCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(kairoCornerShape(12.dp))
                            .clickable { thinkingExpanded = !thinkingExpanded }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Psychology,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    val stepLabel = if (turn.thinkingSteps.isNotEmpty()) {
                                        stringResource(R.string.thinking_steps_label, turn.thinkingSteps.size)
                                    } else {
                                        stringResource(R.string.thinking_label)
                                    }
                                    Text(
                                        text = stepLabel,
                                        color = onSurface,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Icon(
                                    imageVector = if (thinkingExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            AnimatedVisibility(visible = thinkingExpanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    turn.thinkingSteps.forEach { step ->
                                        Text(
                                            text = "• $step",
                                            color = onSurfaceVariant,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    if (turn.thinkingText.isNotBlank()) {
                                        Text(
                                            text = turn.thinkingText,
                                            color = onSurfaceVariant,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                var wasStreaming by remember(turn.id) { mutableStateOf(turn.isStreaming) }
                var shineTrigger by remember(turn.id) { mutableStateOf(false) }
                LaunchedEffect(turn.id, turn.isStreaming) {
                    if (wasStreaming && !turn.isStreaming && turn.response.isNotEmpty()) {
                        shineTrigger = true
                    }
                    wasStreaming = turn.isStreaming
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.matchParentSize().clip(kairoCornerShape(14.dp))) {
                        if (turn.isStreaming) {
                            StarDustParticles(modifier = Modifier.matchParentSize())
                        }
                        ResponseShineSweep(trigger = shineTrigger, modifier = Modifier.matchParentSize())
                    }
                    if (turn.isStreaming && turn.response.isEmpty()) {
                        ThinkingDotsIndicator()
                    } else {
                        RichResponseText(
                            text = turn.response,
                            textColor = onSurface,
                            isStreaming = turn.isStreaming,
                            typingHapticsEnabled = typingHapticsEnabled,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }

                if (turn.responseImage != null) {
                    val responseImageBitmap = remember(turn.responseImage) { turn.responseImage.asImageBitmap() }
                    Image(
                        bitmap = responseImageBitmap,
                        contentDescription = stringResource(R.string.attached_image_from_kairo_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .clip(kairoCornerShape(16.dp))
                    )
                }

                if (!turn.isStreaming && turn.response.isNotEmpty() && turn.versions.size > 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { onSelectVersion(turn.selectedVersionIndex - 1) },
                            enabled = turn.selectedVersionIndex > 0,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier.semantics { contentDescription = "Previous version" }
                        ) {
                            Text("‹", color = onSurfaceVariant)
                        }
                        Text(
                            text = "${turn.selectedVersionIndex + 1}/${turn.versions.size}",
                            color = onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                        TextButton(
                            onClick = { onSelectVersion(turn.selectedVersionIndex + 1) },
                            enabled = turn.selectedVersionIndex < turn.versions.lastIndex,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier.semantics { contentDescription = "Next version" }
                        ) {
                            Text("›", color = onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

@Composable
internal fun ConversationTurnItem(
    turn: ConversationTurn,
    sparkleModifier: Modifier = Modifier,
    typingHapticsEnabled: Boolean = true,
    onSpeak: () -> Unit = {},
    onRegenerate: () -> Unit = {},
    onSelectVersion: (Int) -> Unit = {},
    onThinkHarder: () -> Unit = {},
    onReusePrompt: () -> Unit = {}
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        UserPromptBubble(turn = turn, onReusePrompt = onReusePrompt)
        AiResponseCard(
            turn = turn,
            sparkleModifier = sparkleModifier,
            typingHapticsEnabled = typingHapticsEnabled,
            onSpeak = onSpeak,
            onRegenerate = onRegenerate,
            onSelectVersion = onSelectVersion,
            onThinkHarder = onThinkHarder
        )
    }
}
