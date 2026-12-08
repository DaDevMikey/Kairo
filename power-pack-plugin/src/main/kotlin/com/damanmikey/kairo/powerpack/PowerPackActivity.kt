package com.damanmikey.kairo.powerpack

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.net.toUri
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.File

private val OneUiBg = Color(0xFF010102)
private val OneUiSurface = Color(0xFF17171A)
private val OneUiSurfaceInner = Color(0xFF101012)
private val OneUiSurfaceHigh = Color(0xFF28282D)
private val OneUiAccent = Color(0xFF387AFF)
private val OneUiAccentSoft = Color(0xFFB5D4FF)
private val OneUiTextPrimary = Color(0xFFFFFFFF)
private val OneUiTextSecondary = Color(0xFFA3A3A7)
private val OneUiDivider = Color(0xFF2D2D33)
private val OneUiSuccess = Color(0xFF81C995)
private val OneUiWarning = Color(0xFFFFB74D)
private val OneUiError = Color(0xFFF28B82)

private val OneUiRimBorder = BorderStroke(
    width = 1.dp,
    brush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.12f),
            Color.White.copy(alpha = 0.02f)
        )
    )
)

private val PowerPackColorScheme = darkColorScheme(
    primary = OneUiAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1B3A75),
    onPrimaryContainer = OneUiAccentSoft,
    secondary = OneUiAccentSoft,
    background = OneUiBg,
    onBackground = OneUiTextPrimary,
    surface = OneUiSurface,
    onSurface = OneUiTextPrimary,
    surfaceVariant = OneUiSurfaceHigh,
    onSurfaceVariant = OneUiTextSecondary,
    outlineVariant = OneUiDivider,
    error = OneUiError
)

/**
 * Clean dark One-UI-matching setup & update activity opened from Kairo's plugin card
 * (`kairo.plugin.config_activity`) without cluttering the device app launcher.
 */
class PowerPackActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        val versionName = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")

        setContent {
            MaterialTheme(colorScheme = PowerPackColorScheme) {
                PowerPackScreen(versionName = versionName)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PowerPackScreen(versionName: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var canWriteSettings by remember { mutableStateOf(Settings.System.canWrite(context)) }
    var accessibilityEnabled by remember { mutableStateOf(PowerAccessibilityService.isEnabled(context)) }
    var shizukuStatus by remember { mutableStateOf(ShizukuBridge.status()) }
    var kairoPackage by remember { mutableStateOf(findInstalledKairoPackage(context)) }
    var hasSu by remember { mutableStateOf<Boolean?>(null) }
    var isDirectUid0 by remember { mutableStateOf(ShellRunner.isDirectRootUid()) }
    var pythonPath by remember { mutableStateOf<String?>(null) }
    var runtimeChecked by remember { mutableStateOf(false) }

    var isCheckingUpdates by remember { mutableStateOf(false) }
    var releaseResult by remember { mutableStateOf<GitHubReleaseSummary?>(null) }
    var updateError by remember { mutableStateOf<String?>(null) }

    var isDownloadingApk by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var downloadedApkFile by remember { mutableStateOf<File?>(null) }
    var downloadMessage by remember { mutableStateOf<String?>(null) }

    fun refreshSystemStates() {
        canWriteSettings = Settings.System.canWrite(context)
        accessibilityEnabled = PowerAccessibilityService.isEnabled(context)
        shizukuStatus = ShizukuBridge.status()
        isDirectUid0 = ShellRunner.isDirectRootUid()
        kairoPackage = findInstalledKairoPackage(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshSystemStates()
            }
        }
        val permListener = Shizuku.OnRequestPermissionResultListener { _, _ ->
            mainHandler.post { refreshSystemStates() }
        }
        val binderListener = Shizuku.OnBinderReceivedListener {
            mainHandler.post { refreshSystemStates() }
        }
        val binderDeadListener = Shizuku.OnBinderDeadListener {
            mainHandler.post { refreshSystemStates() }
        }
        Shizuku.addRequestPermissionResultListener(permListener)
        Shizuku.addBinderReceivedListener(binderListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            Shizuku.removeRequestPermissionResultListener(permListener)
            Shizuku.removeBinderReceivedListener(binderListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val suFound = ShellRunner.hasSuBinary()
            val pyFound = NativePythonRunner.findPythonBinary()
            withContext(Dispatchers.Main) {
                hasSu = suFound
                pythonPath = pyFound
                runtimeChecked = true
            }
        }
    }

    fun openExternalUrl(url: String) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, url.toUri())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun triggerCheckUpdates() {
        if (isCheckingUpdates) return
        isCheckingUpdates = true
        updateError = null
        downloadMessage = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                GitHubReleaseClient.fetchLatestRelease(currentVersion = versionName)
            }
            isCheckingUpdates = false
            result.fold(
                onSuccess = { releaseResult = it },
                onFailure = { updateError = it.localizedMessage ?: "Failed to reach GitHub Releases." }
            )
        }
    }

    fun installDownloadedApk(file: File) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            downloadMessage = "Allow 'Install unknown apps' for Kairo Power Pack, then tap Install APK."
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        "package:${context.packageName}".toUri()
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        }.onFailure { err ->
            downloadMessage = err.localizedMessage ?: "Could not launch APK installer."
        }
    }

    fun triggerDownloadApk(apkUrl: String) {
        if (isDownloadingApk) return
        downloadedApkFile?.takeIf { it.isFile }?.let { cached ->
            installDownloadedApk(cached)
            return
        }
        isDownloadingApk = true
        downloadProgress = 0
        downloadMessage = null
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                GitHubReleaseClient.downloadApk(
                    apkUrl = apkUrl,
                    cacheDir = context.cacheDir,
                    currentVersion = versionName,
                    onProgress = { pct -> mainHandler.post { downloadProgress = pct } }
                )
            }
            isDownloadingApk = false
            res.fold(
                onSuccess = { file ->
                    downloadedApkFile = file
                    downloadMessage = "Downloaded ${file.name}."
                    installDownloadedApk(file)
                },
                onFailure = { err ->
                    downloadMessage = err.localizedMessage ?: "Download failed."
                }
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OneUiBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
        ) {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Kairo Power Pack",
                            fontWeight = FontWeight.Bold,
                            color = OneUiTextPrimary
                        )
                        Text(
                            text = "Companion Addon · v$versionName",
                            style = MaterialTheme.typography.labelMedium,
                            color = OneUiAccentSoft
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = OneUiBg,
                    scrolledContainerColor = OneUiBg,
                    titleContentColor = OneUiTextPrimary
                ),
                scrollBehavior = scrollBehavior
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Hero Status Card
                OneUiCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(OneUiAccent.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = OneUiAccent,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GitHub-Edition Tools Ready",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = OneUiTextPrimary
                            )
                            Text(
                                text = "Extends Kairo (including Google Play builds) over verified Messenger IPC.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OneUiTextSecondary
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(label = "Open Source", color = OneUiAccent)
                        StatusBadge(label = "v$versionName", color = OneUiAccentSoft)
                        StatusBadge(
                            label = if (kairoPackage != null) "Kairo Detected" else "Install Kairo",
                            color = if (kairoPackage != null) OneUiSuccess else OneUiWarning
                        )
                    }

                    Text(
                        text = "Enable this addon and grant its permission scopes inside Kairo → Settings → Plugins & Extensions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OneUiTextSecondary
                    )

                    kairoPackage?.let { pkg ->
                        val launchIntent = remember(pkg) {
                            context.packageManager.getLaunchIntentForPackage(pkg)
                        }
                        if (launchIntent != null) {
                            FilledTonalButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = OneUiAccent.copy(alpha = 0.18f),
                                    contentColor = OneUiAccentSoft
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("Open Kairo", fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Permissions & Setup Card
                OneUiCard {
                    Text(
                        text = "Permissions & Setup",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = OneUiAccent
                    )

                    PermissionToggleTile(
                        icon = Icons.Default.Brightness6,
                        title = "Modify System Settings",
                        subtitle = if (canWriteSettings) {
                            "Granted — power_brightness can adjust display brightness directly."
                        } else {
                            "Required for power_brightness. Tap to open Android settings."
                        },
                        checked = canWriteSettings,
                        statusLabel = if (canWriteSettings) "Granted" else "Off",
                        statusColor = if (canWriteSettings) OneUiSuccess else OneUiWarning,
                        onAction = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                        "package:${context.packageName}".toUri()
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    )

                    PermissionToggleTile(
                        icon = Icons.Default.AccessibilityNew,
                        title = "Power Pack UI Automation",
                        subtitle = if (accessibilityEnabled) {
                            "Active — backs power_ui_read, tap, swipe, and global actions."
                        } else {
                            "Disabled — enable \"Kairo Power Pack UI Automation\" in Accessibility."
                        },
                        checked = accessibilityEnabled,
                        statusLabel = if (accessibilityEnabled) "Active" else "Off",
                        statusColor = if (accessibilityEnabled) OneUiSuccess else OneUiWarning,
                        onAction = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    )

                    PermissionToggleTile(
                        icon = Icons.Default.Bolt,
                        title = "Shizuku Privileged Shell",
                        subtitle = when (shizukuStatus) {
                            ShizukuStatus.READY -> "Connected (UID ${ShizukuBridge.getUid() ?: "?"}) — backs elevated power_shell."
                            ShizukuStatus.NEEDS_PERMISSION -> "Shizuku running — tap to grant Power Pack permission."
                            ShizukuStatus.UNAVAILABLE -> "Shizuku not running — start Shizuku or tap to open app."
                        },
                        checked = shizukuStatus == ShizukuStatus.READY,
                        statusLabel = when (shizukuStatus) {
                            ShizukuStatus.READY -> "Ready"
                            ShizukuStatus.NEEDS_PERMISSION -> "Grant"
                            ShizukuStatus.UNAVAILABLE -> "Off"
                        },
                        statusColor = when (shizukuStatus) {
                            ShizukuStatus.READY -> OneUiSuccess
                            ShizukuStatus.NEEDS_PERMISSION -> OneUiWarning
                            ShizukuStatus.UNAVAILABLE -> OneUiTextSecondary
                        },
                        onAction = {
                            when (shizukuStatus) {
                                ShizukuStatus.NEEDS_PERMISSION -> ShizukuBridge.requestPermission()
                                ShizukuStatus.UNAVAILABLE -> {
                                    val launch = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                                    if (launch != null) {
                                        runCatching { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    } else {
                                        openExternalUrl("https://shizuku.rikka.app/")
                                    }
                                }
                                ShizukuStatus.READY -> refreshSystemStates()
                            }
                        }
                    )

                    Surface(
                        color = OneUiSurfaceInner,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Terminal,
                                contentDescription = null,
                                tint = OneUiAccentSoft,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Shell & Python Runtimes",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = OneUiTextPrimary
                                )
                                val runtimeSummary = if (!runtimeChecked) {
                                    "Checking shell & native python3 availability…"
                                } else {
                                    val shellText = when {
                                        isDirectUid0 -> "uid 0 (direct root) + sh"
                                        hasSu == true && shizukuStatus == ShizukuStatus.READY -> "su (root) + Shizuku + sh"
                                        hasSu == true -> "su (root) + sh"
                                        shizukuStatus == ShizukuStatus.READY -> "Shizuku + sh"
                                        else -> "sh (standard)"
                                    }
                                    val pyText = pythonPath ?: "not detected (install Termux/python3)"
                                    "Shell: $shellText\nPython 3: $pyText"
                                }
                                Text(
                                    text = runtimeSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OneUiTextSecondary
                                )
                            }
                        }
                    }
                }

                // Updates & GitHub Source Card
                OneUiCard {
                    Text(
                        text = "Updates & Open Source",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = OneUiAccent
                    )
                    Text(
                        text = "Check the latest DaDevMikey/Kairo release on GitHub or download updated Power Pack APKs directly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OneUiTextSecondary
                    )

                    Button(
                        enabled = !isCheckingUpdates,
                        onClick = ::triggerCheckUpdates,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OneUiAccent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        if (isCheckingUpdates) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Checking GitHub Releases…", fontWeight = FontWeight.SemiBold)
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Check Updates", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    updateError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = OneUiWarning
                        )
                    }

                    releaseResult?.let { rel ->
                        Surface(
                            color = OneUiSurfaceInner,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = buildString {
                                        append("Latest release: ${rel.tagName}")
                                        if (rel.publishedDate.isNotBlank()) append(" (${rel.publishedDate})")
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (rel.hasNewerPowerPack) OneUiSuccess else OneUiTextPrimary
                                )
                                val versionNote = when {
                                    rel.hasNewerPowerPack && rel.powerPackVersion != null ->
                                        "Power Pack v${rel.powerPackVersion} available (installed v$versionName)."
                                    rel.powerPackVersion != null ->
                                        "Power Pack v${rel.powerPackVersion} matches installed v$versionName."
                                    else ->
                                        "Installed Power Pack v$versionName."
                                }
                                Text(
                                    text = versionNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OneUiTextSecondary
                                )

                                rel.powerPackApkUrl?.let { apkUrl ->
                                    if (isDownloadingApk) {
                                        LinearProgressIndicator(
                                            progress = { (downloadProgress / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth(),
                                            color = OneUiAccent,
                                            trackColor = OneUiSurfaceHigh
                                        )
                                    }
                                    FilledTonalButton(
                                        enabled = !isDownloadingApk,
                                        onClick = { triggerDownloadApk(apkUrl) },
                                        shape = RoundedCornerShape(50),
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = OneUiAccent.copy(alpha = 0.20f),
                                            contentColor = OneUiAccentSoft
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Download,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = when {
                                                isDownloadingApk -> "Downloading… $downloadProgress%"
                                                downloadedApkFile?.isFile == true -> "Install Power Pack APK"
                                                else -> "Download Power Pack APK"
                                            },
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                downloadMessage?.let { msg ->
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OneUiAccentSoft
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            openExternalUrl(
                                releaseResult?.htmlUrl ?: GitHubReleaseClient.RELEASES_HTML_URL
                            )
                        },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, OneUiDivider),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Open Releases on GitHub", color = OneUiTextPrimary)
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = OneUiAccentSoft,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { openExternalUrl(GitHubReleaseClient.SOURCE_URL) }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Code,
                            contentDescription = null,
                            tint = OneUiAccentSoft,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "View Source Code",
                                style = MaterialTheme.typography.bodyMedium,
                                color = OneUiTextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = GitHubReleaseClient.SOURCE_URL,
                                style = MaterialTheme.typography.labelSmall,
                                color = OneUiTextSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = OneUiTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Unlocked Tools Reference Card
                OneUiCard {
                    Text(
                        text = "Tools Exposed to Kairo (${PowerPackTool.entries.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = OneUiAccent
                    )
                    PowerPackTool.entries.forEachIndexed { index, tool ->
                        if (index > 0) {
                            HorizontalDivider(color = OneUiDivider)
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "/${tool.wireName}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = OneUiAccentSoft
                                )
                                Text(
                                    text = tool.requiredScopes.joinToString(", "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OneUiTextSecondary
                                )
                            }
                            Text(
                                text = tool.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = OneUiTextSecondary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun OneUiCard(content: @Composable () -> Unit) {
    Surface(
        color = OneUiSurface,
        shape = RoundedCornerShape(26.dp),
        border = OneUiRimBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun StatusBadge(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun PermissionToggleTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    statusLabel: String,
    statusColor: Color,
    onAction: () -> Unit
) {
    Surface(
        color = OneUiSurfaceInner,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onAction)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 64.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) OneUiSuccess else OneUiAccentSoft,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = OneUiTextPrimary
                    )
                    StatusBadge(label = statusLabel, color = statusColor)
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = OneUiTextSecondary
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = { onAction() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = OneUiAccent,
                    uncheckedThumbColor = Color(0xFFD0D0D5),
                    uncheckedTrackColor = OneUiSurfaceHigh,
                    uncheckedBorderColor = Color(0xFF53535B)
                )
            )
        }
    }
}

private fun findInstalledKairoPackage(context: Context): String? {
    val pm = context.packageManager
    return CallerVerifier.ALLOWED_CALLER_PACKAGES.firstOrNull { pkg ->
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
        }.isSuccess
    }
}
