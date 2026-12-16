package com.kairo.agent.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import android.widget.Toast
import java.net.URI
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kairo.agent.R
import com.kairo.agent.agent.ToolConfirmationKind
import com.kairo.agent.data.AgentSettingsStore
import com.kairo.agent.ui.components.KairoAlertDialog as AlertDialog
import com.kairo.agent.ui.components.KairoButton as Button
import com.kairo.agent.ui.components.KairoIcon as Icon
import com.kairo.agent.ui.components.KairoSurface as Surface
import com.kairo.agent.ui.theme.LocalKairoPalette

fun copyTextToClipboard(
    context: Context,
    label: String,
    text: String,
    toastMessage: String? = null,
    sensitive: Boolean = false
) {
    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText(label, text)
    if (sensitive) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
    }
    cb.setPrimaryClip(clip)
    if (!toastMessage.isNullOrBlank()) {
        Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
    }
}

enum class ExternalAccessKind {
    UPDATE_CHECK,
    ONLINE_RELEASE_NOTES,
    PLUGIN_UPDATES,
    PLUGIN_AUTO_UPDATE_TOGGLE,
    APK_DOWNLOAD,
    STARTUP_UPDATE_TOGGLE,
    MCP_CONNECTION,
    EXTERNAL_LINK
}

data class ExternalAccessRequest(
    val kind: ExternalAccessKind,
    val urlOrHost: String,
    val onConfirm: () -> Unit
)

internal const val TOOL_INTERNET_WARNING_KEY = "TOOL_INTERNET"
internal const val TOOL_EXTERNAL_APP_WARNING_KEY = "TOOL_EXTERNAL_APP"

internal fun isWarningKeySuppressed(suppressed: Set<String>, key: String): Boolean = key in suppressed

internal fun addSuppressedWarningKey(suppressed: Set<String>, key: String): Set<String> = suppressed + key

internal fun toolConfirmationWarningKey(kind: ToolConfirmationKind): String? = when (kind) {
    ToolConfirmationKind.INTERNET_CONNECTION -> TOOL_INTERNET_WARNING_KEY
    ToolConfirmationKind.EXTERNAL_APP -> TOOL_EXTERNAL_APP_WARNING_KEY
    ToolConfirmationKind.DEVICE_ACTION,
    ToolConfirmationKind.SENSITIVE_DATA -> null
}

fun isExternalWarningSuppressed(context: Context, key: String): Boolean =
    isWarningKeySuppressed(AgentSettingsStore(context).load().suppressedExternalWarnings, key)

fun suppressExternalWarningKey(context: Context, key: String) {
    val store = AgentSettingsStore(context)
    val current = store.load()
    store.save(current.copy(suppressedExternalWarnings = addSuppressedWarningKey(current.suppressedExternalWarnings, key)))
}

fun resetSuppressedExternalWarnings(context: Context) {
    val store = AgentSettingsStore(context)
    val current = store.load()
    if (current.suppressedExternalWarnings.isNotEmpty()) {
        store.save(current.copy(suppressedExternalWarnings = emptySet()))
    }
}

fun requestExternalAccessOrRun(
    context: Context,
    request: ExternalAccessRequest,
    onShowDialog: (ExternalAccessRequest) -> Unit
) {
    if (AgentSettingsStore(context).load().autoDismissExternalWarnings) {
        request.onConfirm()
        return
    }
    val canSuppress = request.kind != ExternalAccessKind.STARTUP_UPDATE_TOGGLE &&
        request.kind != ExternalAccessKind.PLUGIN_AUTO_UPDATE_TOGGLE
    if (canSuppress && isExternalWarningSuppressed(context, request.kind.name)) {
        request.onConfirm()
    } else {
        onShowDialog(request)
    }
}

internal fun extractDisplayHost(urlOrHost: String): String {
    val trimmed = urlOrHost.trim()
    if (!trimmed.contains("://")) return trimmed
    return runCatching { URI(trimmed).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: trimmed
}

@Composable
fun ExternalAccessWarningDialog(
    request: ExternalAccessRequest,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val linkCopiedMsg = stringResource(R.string.link_copied_toast)
    val allowSuppress = request.kind != ExternalAccessKind.STARTUP_UPDATE_TOGGLE &&
        request.kind != ExternalAccessKind.PLUGIN_AUTO_UPDATE_TOGGLE
    var dontShowAgain by remember(request) { mutableStateOf(false) }
    var autoDismissAll by remember(request) { mutableStateOf(false) }
    var showConfirmAutoDismiss by remember(request) { mutableStateOf(false) }

    LaunchedEffect(request) {
        if (AgentSettingsStore(context).load().autoDismissExternalWarnings ||
            (allowSuppress && isExternalWarningSuppressed(context, request.kind.name))
        ) {
            onDismiss()
            request.onConfirm()
        }
    }

    if (showConfirmAutoDismiss) {
        AutoDismissConfirmDialog(
            onConfirm = {
                showConfirmAutoDismiss = false
                autoDismissAll = true
                val store = AgentSettingsStore(context)
                store.save(store.load().copy(autoDismissExternalWarnings = true))
                onDismiss()
                request.onConfirm()
            },
            onDismiss = {
                showConfirmAutoDismiss = false
                autoDismissAll = false
            }
        )
    }

    val (titleRes, bodyRes) = when (request.kind) {
        ExternalAccessKind.UPDATE_CHECK -> R.string.ext_warn_update_title to R.string.ext_warn_update_body
        ExternalAccessKind.ONLINE_RELEASE_NOTES -> R.string.ext_warn_release_notes_title to R.string.ext_warn_release_notes_body
        ExternalAccessKind.PLUGIN_UPDATES -> R.string.ext_warn_plugin_updates_title to R.string.ext_warn_plugin_updates_body
        ExternalAccessKind.PLUGIN_AUTO_UPDATE_TOGGLE -> R.string.ext_warn_plugin_auto_title to R.string.ext_warn_plugin_auto_body
        ExternalAccessKind.APK_DOWNLOAD -> R.string.ext_warn_apk_download_title to R.string.ext_warn_apk_download_body
        ExternalAccessKind.STARTUP_UPDATE_TOGGLE -> R.string.ext_warn_startup_title to R.string.ext_warn_startup_body
        ExternalAccessKind.MCP_CONNECTION -> R.string.ext_warn_mcp_title to R.string.ext_warn_mcp_body
        ExternalAccessKind.EXTERNAL_LINK -> R.string.ext_warn_link_title to R.string.ext_warn_link_body
    }
    val host = extractDisplayHost(request.urlOrHost)
    val canCopy = request.kind == ExternalAccessKind.EXTERNAL_LINK || request.urlOrHost.startsWith("http")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = onSurface,
        textContentColor = onSurfaceVariant,
        icon = {
            Icon(
                imageVector = if (request.kind == ExternalAccessKind.APK_DOWNLOAD) Icons.Default.Download else Icons.Default.Language,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(stringResource(titleRes), fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(bodyRes),
                    color = onSurface,
                    style = MaterialTheme.typography.bodyMedium
                )
                Surface(
                    color = palette.pill,
                    shape = kairoCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ext_warn_host_label),
                            color = onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            text = host,
                            color = palette.accent,
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (canCopy) {
                    TextButton(
                        onClick = {
                            copyTextToClipboard(context, "Kairo Link", request.urlOrHost, linkCopiedMsg)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.ext_warn_copy_link_btn), color = palette.accent)
                    }
                }
                if (allowSuppress) {
                    DontShowAgainCheckboxRow(
                        checked = dontShowAgain,
                        onCheckedChange = { dontShowAgain = it }
                    )
                    DontShowAgainCheckboxRow(
                        checked = autoDismissAll,
                        label = stringResource(R.string.auto_dismiss_all_checkbox),
                        onCheckedChange = { checked ->
                            if (checked) {
                                showConfirmAutoDismiss = true
                            } else {
                                autoDismissAll = false
                            }
                        }
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (allowSuppress && dontShowAgain) {
                    suppressExternalWarningKey(context, request.kind.name)
                }
                onDismiss()
                request.onConfirm()
            }) {
                Text(stringResource(R.string.ext_warn_connect_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = onSurfaceVariant)
            }
        }
    )
}

@Composable
fun AutoDismissConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = onSurface,
        textContentColor = onSurfaceVariant,
        title = { Text(stringResource(R.string.auto_dismiss_confirm_title), fontWeight = FontWeight.SemiBold) },
        text = {
            val settingsName = stringResource(R.string.settings_title)
            val dataName = stringResource(R.string.settings_section_data)
            Text(stringResource(R.string.auto_dismiss_confirm_body, settingsName, dataName))
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(stringResource(R.string.confirm_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = onSurfaceVariant)
            }
        }
    )
}

@Composable
private fun DontShowAgainCheckboxRow(
    checked: Boolean,
    label: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalKairoPalette.current
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(kairoCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(checkedColor = palette.accent)
        )
        Text(
            text = label ?: stringResource(R.string.dont_show_again_label),
            color = onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
    }
}

enum class InAppLegalDoc {
    PRIVACY_POLICY,
    TERMS_OF_SERVICE
}

@Composable
fun InAppLegalDocumentDialog(
    doc: InAppLegalDoc,
    onDismiss: () -> Unit,
    onOpenOnline: ((String) -> Unit)? = null
) {
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    val (titleRes, markdownRes, webUrl) = when (doc) {
        InAppLegalDoc.PRIVACY_POLICY -> Triple(
            R.string.doc_privacy_title,
            R.string.doc_privacy_markdown,
            "https://kairo.mikeyslabs.xyz/privacy.html"
        )
        InAppLegalDoc.TERMS_OF_SERVICE -> Triple(
            R.string.doc_terms_title,
            R.string.doc_terms_markdown,
            "https://kairo.mikeyslabs.xyz/terms.html"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = onSurface,
        textContentColor = onSurfaceVariant,
        icon = {
            Icon(
                imageVector = Icons.Default.Policy,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(28.dp)
            )
        },
        title = { Text(stringResource(titleRes), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RichResponseText(
                    text = stringResource(markdownRes),
                    textColor = onSurface,
                    isStreaming = false
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.got_it))
            }
        },
        dismissButton = onOpenOnline?.let { openOnline ->
            {
                TextButton(onClick = {
                    onDismiss()
                    openOnline(webUrl)
                }) {
                    Text(stringResource(R.string.doc_view_online), color = palette.accent)
                }
            }
        }
    )
}

@Composable
fun ToolConfirmationDialog(
    toolName: String,
    detail: String,
    kind: ToolConfirmationKind,
    onDecision: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val warningKey = toolConfirmationWarningKey(kind)
    var dontShowAgain by remember(toolName, kind) { mutableStateOf(false) }

    val (title, confirmText, icon) = when (kind) {
        ToolConfirmationKind.INTERNET_CONNECTION -> Triple(
            stringResource(R.string.confirm_internet_title),
            stringResource(R.string.confirm_connect_btn),
            Icons.Default.Language
        )
        ToolConfirmationKind.EXTERNAL_APP -> Triple(
            stringResource(R.string.confirm_external_app_title),
            stringResource(R.string.confirm_open_btn),
            Icons.AutoMirrored.Filled.OpenInNew
        )
        ToolConfirmationKind.DEVICE_ACTION,
        ToolConfirmationKind.SENSITIVE_DATA -> Triple(
            stringResource(R.string.confirm_action_colon, toolName),
            stringResource(R.string.allow),
            Icons.Default.Warning
        )
    }

    AlertDialog(
        onDismissRequest = { onDecision(false) },
        containerColor = palette.surface,
        titleContentColor = onSurface,
        textContentColor = onSurfaceVariant,
        icon = { Icon(icon, contentDescription = null, tint = palette.accent) },
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(detail, color = onSurface, style = MaterialTheme.typography.bodyMedium)
                if (warningKey != null) {
                    DontShowAgainCheckboxRow(
                        checked = dontShowAgain,
                        onCheckedChange = { dontShowAgain = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (warningKey != null && dontShowAgain) {
                    suppressExternalWarningKey(context, warningKey)
                }
                onDecision(true)
            }) { Text(confirmText) }
        },
        dismissButton = {
            TextButton(onClick = { onDecision(false) }) {
                Text(stringResource(R.string.cancel), color = onSurfaceVariant)
            }
        }
    )
}
