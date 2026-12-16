package com.kairo.agent

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tour
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kairo.agent.agent.PluginToolBridge
import com.kairo.agent.data.AgentSettingsStore
import com.kairo.agent.data.KairoPlugin
import com.kairo.agent.data.PluginCategory
import com.kairo.agent.data.PluginManager
import com.kairo.agent.ui.components.KairoButton as Button
import com.kairo.agent.ui.components.KairoCircularProgressIndicator as CircularProgressIndicator
import com.kairo.agent.ui.components.KairoFilledTonalButton as FilledTonalButton
import com.kairo.agent.ui.components.KairoFilterChip as FilterChip
import com.kairo.agent.ui.components.KairoIcon as Icon
import com.kairo.agent.ui.components.KairoLinearProgressIndicator as LinearProgressIndicator
import com.kairo.agent.ui.components.KairoOutlinedButton as OutlinedButton
import com.kairo.agent.ui.components.KairoSurface as Surface
import com.kairo.agent.ui.components.KairoSwitch as Switch
import com.kairo.agent.ui.components.kairoCornerShape
import com.kairo.agent.ui.theme.GemmATheme
import com.kairo.agent.ui.theme.LocalKairoPalette
import com.kairo.agent.ui.theme.LocalSesl9Enabled
import com.kairo.agent.ui.theme.oneUiSurfaceRim
import com.kairo.agent.update.AppEdition
import com.kairo.agent.update.PendingUpdateTracker
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Hidden developer & plugin-authoring workbench (`DebugMainActivity`).
 * Unlocked from Settings -> Updates & About by tapping the version footer 7 times.
 */
class DebugMainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.kairo.agent.data.LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val ctx = LocalContext.current
            var pluginRev by remember { mutableIntStateOf(0) }
            val allPlugins = remember(ctx, pluginRev) { PluginManager.discoverPlugins(ctx) }
            val themePlugins = remember(allPlugins) {
                allPlugins.filter { it.category == PluginCategory.THEME }
            }
            var useActiveTheme by remember { mutableStateOf(true) }
            var selectedThemePkg by remember { mutableStateOf<String?>(null) }
            val overridePlugin = remember(themePlugins, selectedThemePkg) {
                selectedThemePkg?.let { pkg -> themePlugins.firstOrNull { it.packageName == pkg } }
            }

            GemmATheme(
                darkTheme = true,
                overrideThemePlugin = overridePlugin,
                useActivePlugin = useActiveTheme
            ) {
                DebugWorkbenchScreen(
                    allPlugins = allPlugins,
                    themePlugins = themePlugins,
                    useActiveTheme = useActiveTheme,
                    selectedThemePkg = selectedThemePkg,
                    onSelectStockTheme = {
                        useActiveTheme = false
                        selectedThemePkg = null
                    },
                    onSelectPluginTheme = { plugin ->
                        useActiveTheme = true
                        selectedThemePkg = plugin?.packageName
                    },
                    onRefreshPlugins = {
                        pluginRev++
                    },
                    onTriggerMainDebugAction = { action ->
                        if (action == MainActivity.DEBUG_ACTION_RERUN_SETUP) {
                            val store = AgentSettingsStore(ctx)
                            store.save(store.load().copy(hasCompletedOnboarding = false))
                        }
                        val intent = Intent(ctx, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            putExtra(MainActivity.EXTRA_DEBUG_ACTION, action)
                        }
                        startActivity(intent)
                        finish()
                    },
                    onBack = { finish() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DebugWorkbenchScreen(
    allPlugins: List<KairoPlugin>,
    themePlugins: List<KairoPlugin>,
    useActiveTheme: Boolean,
    selectedThemePkg: String?,
    onSelectStockTheme: () -> Unit,
    onSelectPluginTheme: (KairoPlugin?) -> Unit,
    onRefreshPlugins: () -> Unit,
    onTriggerMainDebugAction: (String) -> Unit,
    onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val palette = LocalKairoPalette.current
    val seslOn = LocalSesl9Enabled.current
    val scope = rememberCoroutineScope()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val cardShape = kairoCornerShape(palette.cornerDp.dp)

    val pkgInfo = remember(ctx) {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
    }
    val pkgVersionCode = remember(pkgInfo) {
        pkgInfo?.let { androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(it) } ?: 0L
    }
    var pendingMap by remember(ctx) { mutableStateOf(PendingUpdateTracker.getPendingDownloads(ctx)) }
    val settingsStore = remember(ctx) { AgentSettingsStore(ctx) }
    val initialSettings = remember(ctx) { settingsStore.load() }
    var showDebugShortcut by remember(ctx) { mutableStateOf(initialSettings.showDebugShortcut) }
    var debugEffectOverride by remember(ctx) { mutableStateOf(initialSettings.debugEasterEggOverride) }
    var debugMonth by remember(ctx) { mutableIntStateOf(initialSettings.debugDateMonth) }
    var debugDay by remember(ctx) { mutableIntStateOf(initialSettings.debugDateDay) }

    // Plugin Sandbox state
    val addonPlugins = remember(allPlugins) { allPlugins.filter { it.category == PluginCategory.ADDON } }
    var selectedAddonPkg by remember(addonPlugins) { mutableStateOf(addonPlugins.firstOrNull()?.packageName) }
    val selectedAddon = addonPlugins.firstOrNull { it.packageName == selectedAddonPkg }
    var toolNameInput by remember(selectedAddonPkg) {
        mutableStateOf(selectedAddon?.tools?.firstOrNull()?.name ?: "power_release_check")
    }
    var toolArgsInput by remember { mutableStateOf("{}") }
    var sandboxOutput by remember { mutableStateOf("") }
    var sandboxBusy by remember { mutableStateOf(false) }

    // UI Component Gallery state
    var sampleSwitchA by remember { mutableStateOf(true) }
    var sampleSwitchB by remember { mutableStateOf(false) }
    var sampleChipIdx by remember { mutableIntStateOf(0) }
    var sampleText by remember { mutableStateOf("Hello from DebugMainActivity") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .systemBarsPadding()
    ) {
        TopAppBar(
            title = { Text("DebugMainActivity", fontWeight = FontWeight.SemiBold) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = palette.bg,
                titleContentColor = onSurface,
                navigationIconContentColor = onSurface
            )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Build & Setup Tools
            Surface(
                color = palette.surface,
                shape = cardShape,
                modifier = Modifier.fillMaxWidth().oneUiSurfaceRim(palette.cornerDp.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.BugReport, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Text("Build & Setup Tools", color = palette.accent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        text = "Package: ${ctx.packageName}\nVersion: ${pkgInfo?.versionName ?: "?"} (code $pkgVersionCode)\nEdition: ${if (AppEdition.allowInAppApkDownload) "GitHub APK" else "Google Play"}\nOne UI SESL9: ${if (seslOn) "ON" else "OFF (Stock)"}",
                        color = onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Show Debug shortcut in Settings",
                                color = onSurface,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Pin a quick Debug Tools entry on the main Settings screen",
                                color = onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = showDebugShortcut,
                            onCheckedChange = { enabled ->
                                showDebugShortcut = enabled
                                settingsStore.save(settingsStore.load().copy(showDebugShortcut = enabled))
                            }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onTriggerMainDebugAction(MainActivity.DEBUG_ACTION_REPLAY_TOUR) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Tour, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("App Tour")
                        }
                        OutlinedButton(
                            onClick = { onTriggerMainDebugAction(MainActivity.DEBUG_ACTION_RERUN_SETUP) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restart Setup")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { ctx.startActivity(Intent(ctx, SettingsActivity::class.java)) },
                            modifier = Modifier.weight(1f)
                        ) { Text("SettingsActivity") }
                        OutlinedButton(
                            onClick = { ctx.startActivity(Intent(ctx, AboutActivity::class.java)) },
                            modifier = Modifier.weight(1f)
                        ) { Text("AboutActivity") }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (AppEdition.allowInAppApkDownload) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val clazz = Class.forName("com.kairo.agent.UpdatesActivity")
                                        ctx.startActivity(Intent(ctx, clazz))
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("UpdatesActivity") }
                        }
                        OutlinedButton(
                            onClick = { ctx.startActivity(Intent(ctx, AssistantOverlayActivity::class.java)) },
                            modifier = Modifier.weight(1f)
                        ) { Text("OverlayActivity") }
                    }
                    if (pendingMap.isNotEmpty()) {
                        Text(
                            text = "Pending tracked updates: " + pendingMap.entries.joinToString { "${it.key} -> v${it.value}" },
                            color = onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                        OutlinedButton(
                            onClick = {
                                pendingMap.keys.forEach { pkg ->
                                    PendingUpdateTracker.markVerifiedInstalled(ctx, pkg, "cleared")
                                }
                                pendingMap = PendingUpdateTracker.getPendingDownloads(ctx)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Clear Pending Update Tracker") }
                    }
                }
            }

            // 1b. Seasonal Effects & Icon Date Simulator
            Surface(
                color = palette.surface,
                shape = cardShape,
                modifier = Modifier.fillMaxWidth().oneUiSurfaceRim(palette.cornerDp.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Text("Seasonal Effects & Icon Simulator", color = palette.accent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    val currentSnapshot = settingsStore.load().copy(
                        debugDateMonth = debugMonth,
                        debugDateDay = debugDay,
                        debugEasterEggOverride = debugEffectOverride
                    )
                    val resolvedAutoIcon = com.kairo.agent.data.AppIconManager.currentEffectiveVariant(
                        currentSnapshot.copy(appIconMode = com.kairo.agent.data.AppIconMode.AUTO)
                    )
                    val resolvedEffect = com.kairo.agent.data.AppIconManager.currentEasterEgg(currentSnapshot)
                    Text(
                        text = "Auto Icon -> ${resolvedAutoIcon.name} | Active Effect -> ${resolvedEffect.name}",
                        color = onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Simulated Date (for Auto Icon + Date Effects)",
                        color = onSurface,
                        style = MaterialTheme.typography.labelLarge
                    )
                    val datePresets = listOf(
                        Triple(0, 0, "Real Date"),
                        Triple(10, 31, "Oct 31 (Halloween)"),
                        Triple(11, 20, "Nov 20 (Sinterklaas)"),
                        Triple(12, 5, "Dec 5 (Pakjesavond)"),
                        Triple(12, 25, "Dec 25 (Christmas)"),
                        Triple(1, 1, "Jan 1 (New Year)"),
                        Triple(4, 27, "Apr 27 (King's Day)")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        datePresets.forEach { (m, d, label) ->
                            val selected = debugMonth == m && debugDay == d
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    debugMonth = m
                                    debugDay = d
                                    val updated = settingsStore.load().copy(debugDateMonth = m, debugDateDay = d)
                                    settingsStore.save(updated)
                                    settingsStore.syncLauncherIcon(updated)
                                    Toast.makeText(ctx, "Date set to $label", Toast.LENGTH_SHORT).show()
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    Text(
                        text = "Force Seasonal Effect Override",
                        color = onSurface,
                        style = MaterialTheme.typography.labelLarge
                    )
                    val effectOptions = listOf(
                        "" to "Auto (By Date)",
                        "NONE" to "Force Off",
                        com.kairo.agent.data.IconEasterEgg.KINGS_DAY_CONFETTI.name to "King's Day Confetti",
                        com.kairo.agent.data.IconEasterEgg.SINTERKLAAS_TREATS.name to "Sinterklaas Treats",
                        com.kairo.agent.data.IconEasterEgg.CHRISTMAS_SNOW.name to "Winter Snow",
                        com.kairo.agent.data.IconEasterEgg.NEW_YEAR_FIREWORKS.name to "New Year Fireworks",
                        com.kairo.agent.data.IconEasterEgg.HALLOWEEN_SPOOKY.name to "Halloween Home"
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        effectOptions.forEach { (key, label) ->
                            FilterChip(
                                selected = debugEffectOverride == key,
                                onClick = {
                                    debugEffectOverride = key
                                    val updated = settingsStore.load().copy(debugEasterEggOverride = key)
                                    settingsStore.save(updated)
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            // 2. Plugin Developer Workbench
            Surface(
                color = palette.surface,
                shape = cardShape,
                modifier = Modifier.fillMaxWidth().oneUiSurfaceRim(palette.cornerDp.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Build, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Text("Plugin Dev Sandbox (${allPlugins.size})", color = palette.accent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        IconButton(onClick = onRefreshPlugins) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh plugins", tint = palette.accent)
                        }
                    }
                    allPlugins.forEach { p ->
                        Text(
                            text = "• ${p.name} (${p.packageName}) v${p.versionName} [${p.category}] • inline=${p.supportsInlineSettings} • tools=${p.tools.size}",
                            color = onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (addonPlugins.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            addonPlugins.forEach { p ->
                                FilterChip(
                                    selected = p.packageName == selectedAddonPkg,
                                    onClick = { selectedAddonPkg = p.packageName },
                                    label = { Text(p.name) }
                                )
                            }
                        }
                        selectedAddon?.let { addon ->
                            OutlinedTextField(
                                value = toolNameInput,
                                onValueChange = { toolNameInput = it },
                                label = { Text("Tool name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = toolArgsInput,
                                onValueChange = { toolArgsInput = it },
                                label = { Text("Args JSON") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    enabled = !sandboxBusy,
                                    onClick = {
                                        sandboxBusy = true
                                        scope.launch {
                                            val res = PluginToolBridge.fetchPluginSettings(ctx, addon)
                                            sandboxOutput = "Settings IPC ok=${res.success} (${res.items.size} items):\n" +
                                                res.items.joinToString("\n") { "- [${it.type}] ${it.key}: ${it.title} (checked=${it.checked})" }
                                            sandboxBusy = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Test Settings IPC") }
                                Button(
                                    enabled = !sandboxBusy,
                                    onClick = {
                                        val spec = addon.tools.firstOrNull { it.name == toolNameInput.trim() }
                                            ?: addon.tools.firstOrNull()
                                        if (spec == null) {
                                            Toast.makeText(ctx, "No tools declared by plugin", Toast.LENGTH_SHORT).show()
                                        } else {
                                            sandboxBusy = true
                                            scope.launch {
                                                val args = runCatching { JSONObject(toolArgsInput) }.getOrElse { JSONObject() }
                                                val res = PluginToolBridge.invokePluginTool(
                                                    ctx,
                                                    addon,
                                                    spec,
                                                    args,
                                                    PluginToolBridge.bindAuthorization(addon, spec)
                                                )
                                                sandboxOutput = "Tool ${spec.name} success=${res.success}\nSummary: ${res.summary}\nOutput:\n${res.resultData}"
                                                sandboxBusy = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Run Tool")
                                }
                            }
                            if (sandboxOutput.isNotBlank()) {
                                Text(sandboxOutput, color = onSurface, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            // 3. UI Component Gallery (Stock vs Custom Theme)
            Surface(
                color = palette.surface,
                shape = cardShape,
                modifier = Modifier.fillMaxWidth().oneUiSurfaceRim(palette.cornerDp.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Text("UI Component Gallery", color = palette.accent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !useActiveTheme,
                            onClick = onSelectStockTheme,
                            label = { Text("Stock Kairo") }
                        )
                        FilterChip(
                            selected = useActiveTheme && selectedThemePkg == null,
                            onClick = { onSelectPluginTheme(null) },
                            label = { Text("Active Default") }
                        )
                        themePlugins.forEach { tp ->
                            FilterChip(
                                selected = useActiveTheme && selectedThemePkg == tp.packageName,
                                onClick = { onSelectPluginTheme(tp) },
                                label = { Text(tp.name) }
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {}, modifier = Modifier.weight(1f)) { Text("Primary") }
                        FilledTonalButton(onClick = {}, modifier = Modifier.weight(1f)) { Text("Tonal") }
                        OutlinedButton(onClick = {}, modifier = Modifier.weight(1f)) { Text("Outlined") }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("KairoSwitch (ON)", color = onSurface, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = sampleSwitchA, onCheckedChange = { sampleSwitchA = it }, label = "Sample A")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("KairoSwitch (OFF)", color = onSurface, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = sampleSwitchB, onCheckedChange = { sampleSwitchB = it }, label = "Sample B")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Chip 1", "Chip 2", "Chip 3").forEachIndexed { idx, label ->
                            FilterChip(
                                selected = sampleChipIdx == idx,
                                onClick = { sampleChipIdx = idx },
                                label = { Text(label) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        LinearProgressIndicator(progress = { 0.65f }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(
                        value = sampleText,
                        onValueChange = { sampleText = it },
                        label = { Text("Sample OutlinedTextField") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
