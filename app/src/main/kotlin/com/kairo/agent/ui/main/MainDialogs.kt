package com.kairo.agent.ui.main

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import com.kairo.agent.ui.components.GemmASparkleIcon
import com.kairo.agent.ui.components.KairoAlertDialog as AlertDialog
import com.kairo.agent.ui.components.KairoButton as Button
import com.kairo.agent.ui.components.KairoFilterChip as FilterChip
import com.kairo.agent.ui.components.KairoIcon as Icon
import com.kairo.agent.ui.components.KairoSurface as Surface
import com.kairo.agent.ui.components.kairoCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kairo.agent.R
import com.kairo.agent.data.CustomMacro
import com.kairo.agent.data.LocaleHelper
import com.kairo.agent.data.PluginCategory
import com.kairo.agent.data.PluginManager
import com.kairo.agent.data.normalizeMacroTrigger
import com.kairo.agent.ui.components.RichResponseText
import com.kairo.agent.ui.theme.LocalKairoPalette

val KairoLanguages = listOf(
    "en" to "English",
    "nl" to "Nederlands",
    "de" to "Deutsch",
    "ru" to "Русский"
)

@Composable
fun AppLanguagePickerRow(
    selectedAppLang: String,
    selectedModelLang: String,
    onSelectAppAndModelLang: (appLang: String, modelLang: String) -> Unit,
    accentColor: Color = Color.Unspecified
) {
    val context = LocalContext.current
    val palette = LocalKairoPalette.current
    val resolvedAccent = if (accentColor == Color.Unspecified) palette.accent else accentColor
    var pendingChoice by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pluginRevision by remember { mutableIntStateOf(0) }

    LifecycleResumeEffect(Unit) {
        pluginRevision++
        onPauseOrDispose { }
    }

    DisposableEffect(context) {
        val prefs = context.getSharedPreferences(PluginManager.PREFS, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            pluginRevision++
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    pendingChoice?.let { (code, label) ->
        AlertDialog(
            onDismissRequest = { pendingChoice = null },
            containerColor = palette.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text(stringResource(R.string.model_lang_prompt_title, label), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.model_lang_prompt_body, label)) },
            confirmButton = {
                Button(onClick = {
                    pendingChoice = null
                    onSelectAppAndModelLang(code, code)
                    LocaleHelper.applyAppLanguage(context, code, recreateActivity = true)
                }) { Text(stringResource(R.string.model_lang_yes, label)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingChoice = null
                    onSelectAppAndModelLang(code, selectedModelLang)
                    LocaleHelper.applyAppLanguage(context, code, recreateActivity = true)
                }) {
                    Text(stringResource(R.string.model_lang_keep), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    val languages = remember(context, pluginRevision) {
        val base = KairoLanguages.toMutableList()
        val langPlugins = PluginManager.discoverPlugins(context)
            .filter {
                it.category == PluginCategory.LANGUAGE_PACK &&
                    !it.langCode.isNullOrBlank() &&
                    PluginManager.isPluginEnabled(context, it)
            }
        langPlugins.forEach { p ->
            val code = p.langCode!!
            if (base.none { it.first == code }) base.add(code to p.name)
        }
        base
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.preferred_language), color = resolvedAccent, style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            languages.forEach { (code, label) ->
                FilterChip(
                    selected = selectedAppLang == code,
                    onClick = { pendingChoice = code to label },
                    label = { Text(label) }
                )
            }
        }
    }
}

@Composable
fun WhatsNewChangelogDialog(
    versionName: String,
    changelogMarkdown: String,
    onDismiss: () -> Unit
) {
    val palette = LocalKairoPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = { Text(stringResource(R.string.whats_new_title, versionName), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                RichResponseText(text = changelogMarkdown, textColor = MaterialTheme.colorScheme.onSurface)
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text(stringResource(R.string.got_it)) }
        }
    )
}

@Composable
internal fun IntroTourDialog(
    step: Int,
    onStepChange: (Int) -> Unit,
    onTryPrompt: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val tourSteps = listOf(
        Triple(
            stringResource(R.string.tour_1_title),
            stringResource(R.string.tour_1_desc),
            stringResource(R.string.tour_1_example)
        ),
        Triple(
            stringResource(R.string.tour_2_title),
            stringResource(R.string.tour_2_desc),
            stringResource(R.string.tour_2_example)
        ),
        Triple(
            stringResource(R.string.tour_3_title),
            stringResource(R.string.tour_3_desc),
            stringResource(R.string.tour_3_example)
        ),
        Triple(
            stringResource(R.string.tour_4_title),
            stringResource(R.string.tour_4_desc),
            stringResource(R.string.tour_4_example)
        )
    )
    val safeIndex = step.coerceIn(0, tourSteps.lastIndex)
    val (title, desc, example) = tourSteps[safeIndex]
    val isLast = safeIndex == tourSteps.lastIndex

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = onSurface,
        textContentColor = onSurfaceVariant,
        icon = { GemmASparkleIcon(size = 36.dp, isAnimating = true) },
        title = { Text("$title (${safeIndex + 1}/${tourSteps.size})", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(desc, style = MaterialTheme.typography.bodyMedium, color = onSurface)
                Surface(
                    color = palette.pill,
                    shape = kairoCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val clean = example.substringAfter('"').substringBeforeLast('"')
                            if (!isLast && clean.isNotBlank() && clean != example) {
                                onTryPrompt(clean)
                                onDismiss()
                            }
                        }
                ) {
                    Text(
                        text = example,
                        color = palette.accent,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (isLast) onDismiss() else onStepChange(safeIndex + 1)
            }) {
                Text(stringResource(if (isLast) R.string.tour_ready_cta else R.string.next))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.skip), color = onSurfaceVariant)
            }
        }
    )
}

@Composable
internal fun ManageMacrosDialog(
    macros: List<CustomMacro>,
    onSaveMacro: (CustomMacro) -> Unit,
    onDeleteMacro: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    var editingId by remember { mutableStateOf<String?>(null) }
    var triggerDraft by remember { mutableStateOf("") }
    var titleDraft by remember { mutableStateOf("") }
    var templateDraft by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = onSurface,
        textContentColor = onSurfaceVariant,
        title = { Text(stringResource(R.string.macros_manage_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.macros_manage_sub), color = onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = triggerDraft,
                    onValueChange = { triggerDraft = it },
                    label = { Text(stringResource(R.string.macros_trigger_label)) },
                    placeholder = { Text("/morning") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    label = { Text(stringResource(R.string.macros_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = templateDraft,
                    onValueChange = { templateDraft = it },
                    label = { Text(stringResource(R.string.macros_prompt_label)) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = templateDraft.isNotBlank(),
                    onClick = {
                        val normTrigger = normalizeMacroTrigger(triggerDraft.ifBlank { titleDraft })
                        onSaveMacro(
                            CustomMacro(
                                id = editingId ?: java.util.UUID.randomUUID().toString(),
                                trigger = normTrigger,
                                title = titleDraft.trim().ifBlank { normTrigger },
                                promptTemplate = templateDraft.trim()
                            )
                        )
                        editingId = null
                        triggerDraft = ""
                        titleDraft = ""
                        templateDraft = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" " + stringResource(R.string.macros_save_btn))
                }
                if (macros.isNotEmpty()) {
                    macros.forEach { m ->
                        Surface(
                            color = palette.pill,
                            shape = kairoCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingId = m.id
                                    triggerDraft = "/${m.trigger}"
                                    titleDraft = m.title
                                    templateDraft = m.promptTemplate
                                }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("/${m.trigger} • ${m.title}", color = palette.accent, style = MaterialTheme.typography.labelLarge)
                                    Text(m.promptTemplate, color = onSurface, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                }
                                IconButton(onClick = { onDeleteMacro(m.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.delete), tint = onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.got_it), color = palette.accent) }
        }
    )
}
