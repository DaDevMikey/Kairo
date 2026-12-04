package com.kairo.agent.ui.main

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kairo.agent.R
import com.kairo.agent.ui.components.GemmASparkleIcon
import com.kairo.agent.ui.components.KairoButton as Button
import com.kairo.agent.ui.components.KairoCircularProgressIndicator as CircularProgressIndicator
import com.kairo.agent.ui.components.KairoIcon as Icon
import com.kairo.agent.ui.components.KairoOutlinedButton as OutlinedButton
import com.kairo.agent.ui.components.KairoSurface as Surface
import com.kairo.agent.ui.components.RichResponseText
import com.kairo.agent.ui.theme.LocalKairoPalette
import com.kairo.agent.ui.theme.LocalSesl9Enabled
import com.kairo.agent.ui.theme.oneUiSurfaceRim
import com.kairo.agent.update.UpdateCheckResult
import com.kairo.agent.update.UpdateChecker
import kotlinx.coroutines.launch
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

private enum class UpdateDownloadStage {
    IDLE,
    DOWNLOADING,
    DOWNLOADED,
    NEED_PERMISSION,
    ERROR
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun UpdateScreen(
    isChecking: Boolean,
    updateStatus: UpdateCheckResult?,
    onBack: () -> Unit,
    onCheckUpdates: () -> Unit,
    onIgnoreVersion: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalKairoPalette.current
    val checker = remember(context) { UpdateChecker(context) }

    var backProgress by remember { mutableFloatStateOf(0f) }
    var backSwipeEdge by remember { mutableIntStateOf(0) }
    PredictiveBackHandler { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                backProgress = backEvent.progress.coerceIn(0f, 1f)
                backSwipeEdge = backEvent.swipeEdge
            }
            backProgress = 0f
            onBack()
        } catch (_: CancellationException) {
            backProgress = 0f
        }
    }

    LaunchedEffect(Unit) {
        onCheckUpdates()
    }

    var previewUpdate by remember { mutableStateOf<UpdateCheckResult.UpdateAvailable?>(null) }
    val effectiveStatus = previewUpdate ?: updateStatus

    var downloadStage by remember { mutableStateOf(UpdateDownloadStage.IDLE) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(0L) }
    var downloadedApkFile by remember { mutableStateOf<File?>(null) }
    var downloadError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val scale = 1f - (backProgress * 0.08f)
                scaleX = scale
                scaleY = scale
                translationX = if (backSwipeEdge == 0) backProgress * 48f else -backProgress * 48f
                alpha = 1f - (backProgress * 0.15f)
            }
            .clip(RoundedCornerShape((backProgress * 28f).dp))
            .background(palette.bg)
            .systemBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = Color(0xFFE3E3E3)
                )
            }
            Text(
                text = "Software update",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFE3E3E3)
            )
        }

        val phaseKey = when {
            isChecking || effectiveStatus == null -> "checking"
            effectiveStatus is UpdateCheckResult.UpdateAvailable -> "available_${effectiveStatus.latestVersion}"
            effectiveStatus is UpdateCheckResult.UpToDate -> "uptodate"
            else -> "unavailable"
        }

        AnimatedContent(
            targetState = phaseKey,
            transitionSpec = {
                (fadeIn(tween(340)) + slideInVertically(tween(340)) { it / 12 }) togetherWith
                    (fadeOut(tween(220)) + slideOutVertically(tween(220)) { -it / 12 })
            },
            modifier = Modifier.fillMaxSize(),
            label = "update_phase"
        ) { key ->
            when {
                key == "checking" -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(44.dp))
                            Text(
                                text = "Checking for updates…",
                                color = Color(0xFFE3E3E3),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Current version: v${checker.currentVersionName()}",
                                color = Color(0xFF9AA0A6),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                effectiveStatus is UpdateCheckResult.UpdateAvailable -> {
                    val upd = effectiveStatus
                    val displayVer = upd.latestVersion.removePrefix("v").removePrefix("V")
                    val targetApkFile = remember(upd.latestVersion) {
                        val safeName = "Kairo-${upd.latestVersion}.apk".replace(Regex("[^a-zA-Z0-9._-]"), "_")
                        File(File(context.cacheDir, "updates"), safeName)
                    }
                    LaunchedEffect(upd.latestVersion) {
                        if (targetApkFile.exists() && targetApkFile.length() > 0L && downloadStage == UpdateDownloadStage.IDLE) {
                            downloadedApkFile = targetApkFile
                            downloadStage = UpdateDownloadStage.DOWNLOADED
                        }
                    }
                    val rawProgress = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                    val animatedProgress by animateFloatAsState(
                        targetValue = rawProgress,
                        animationSpec = tween(180),
                        label = "dl_progress"
                    )
                    val isInstallReady = downloadStage == UpdateDownloadStage.DOWNLOADED || downloadStage == UpdateDownloadStage.NEED_PERMISSION

                    fun triggerInstall(file: File) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                            downloadStage = UpdateDownloadStage.NEED_PERMISSION
                            val permIntent = Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${context.packageName}")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(permIntent) }
                            return
                        }
                        checker.launchApkInstaller(file).onFailure { err ->
                            downloadError = err.localizedMessage ?: "Failed to launch installer"
                            downloadStage = UpdateDownloadStage.ERROR
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Top One UI-style Version Header
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Kairo $displayVer",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFFFFF)
                            )
                            Text(
                                text = "Current version: v${upd.currentVersion} • ${if (isInstallReady) "Ready to install" else "Ready to download"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isInstallReady) Color(0xFF81C995) else Color(0xFFA3A3A7)
                            )
                        }

                        // Official Update Banner
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(176.dp)
                                .clip(RoundedCornerShape(palette.cornerDp.dp))
                                .oneUiSurfaceRim(palette.cornerDp.dp)
                        ) {
                            Image(
                                painter = painterResource(R.drawable.kairo_update_banner),
                                contentDescription = "Kairo $displayVer update banner",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // What's New / Release Notes Card
                        Surface(
                            color = palette.surface,
                            shape = RoundedCornerShape(palette.cornerDp.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .oneUiSurfaceRim(palette.cornerDp.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "What's new in $displayVer",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accent
                                )
                                RichResponseText(
                                    text = upd.releaseNotes.ifBlank { "Performance improvements, bug fixes, and the latest Kairo features." },
                                    textColor = Color(0xFFE3E3E3),
                                    isStreaming = false
                                )
                            }
                        }

                        // Download / Install Progress & Actions
                        Surface(
                            color = palette.surface,
                            shape = RoundedCornerShape(palette.cornerDp.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .oneUiSurfaceRim(palette.cornerDp.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                when (downloadStage) {
                                    UpdateDownloadStage.IDLE -> {
                                        Button(
                                            onClick = {
                                                val url = upd.apkUrl
                                                if (url.isNullOrBlank()) {
                                                    onOpenUrl(upd.releaseUrl)
                                                    return@Button
                                                }
                                                downloadStage = UpdateDownloadStage.DOWNLOADING
                                                downloadedBytes = 0L
                                                totalBytes = 0L
                                                downloadError = null
                                                scope.launch {
                                                    val res = checker.downloadApkFile(
                                                        apkUrl = url,
                                                        fileName = "Kairo-${upd.latestVersion}.apk"
                                                    ) { dl, total ->
                                                        downloadedBytes = dl
                                                        totalBytes = total
                                                    }
                                                    res.fold(
                                                        onSuccess = { file ->
                                                            downloadedApkFile = file
                                                            downloadStage = UpdateDownloadStage.DOWNLOADED
                                                        },
                                                        onFailure = { err ->
                                                            downloadError = err.localizedMessage ?: "Download failed"
                                                            downloadStage = UpdateDownloadStage.ERROR
                                                        }
                                                    )
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Download")
                                        }
                                    }

                                    UpdateDownloadStage.DOWNLOADING -> {
                                        val pct = (rawProgress * 100f).toInt()
                                        val dlMb = downloadedBytes / (1024f * 1024f)
                                        val totalMb = totalBytes / (1024f * 1024f)
                                        Text(
                                            text = if (totalBytes > 0L) {
                                                String.format("Downloading… %d%% (%.1f / %.1f MB)", pct, dlMb, totalMb)
                                            } else {
                                                String.format("Downloading… %.1f MB", dlMb)
                                            },
                                            color = Color(0xFFE3E3E3),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (totalBytes > 0L) {
                                            LinearProgressIndicator(
                                                progress = { animatedProgress },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(8.dp)
                                                    .clip(RoundedCornerShape(4.dp)),
                                                color = palette.accent,
                                                trackColor = Color(0xFF2B2F38)
                                            )
                                        } else {
                                            LinearProgressIndicator(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(8.dp)
                                                    .clip(RoundedCornerShape(4.dp)),
                                                color = palette.accent,
                                                trackColor = Color(0xFF2B2F38)
                                            )
                                        }
                                    }

                                    UpdateDownloadStage.DOWNLOADED -> {
                                        Text(
                                            text = "Update downloaded and ready to install.",
                                            color = Color(0xFF81C995),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Button(
                                            onClick = { downloadedApkFile?.let(::triggerInstall) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Install now")
                                        }
                                    }

                                    UpdateDownloadStage.NEED_PERMISSION -> {
                                        Text(
                                            text = "Allow \"Install unknown apps\" for Kairo in Android Settings, then tap Install now.",
                                            color = Color(0xFFFFB74D),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Button(
                                            onClick = { downloadedApkFile?.let(::triggerInstall) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Install now")
                                        }
                                    }

                                    UpdateDownloadStage.ERROR -> {
                                        Text(
                                            text = downloadError ?: "Could not download update.",
                                            color = Color(0xFFF28B82),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Button(
                                            onClick = { downloadStage = UpdateDownloadStage.IDLE },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Retry")
                                        }
                                        OutlinedButton(
                                            onClick = { onOpenUrl(upd.releaseUrl) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Open on GitHub")
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    TextButton(onClick = onBack) {
                                        Text(
                                            text = if (isInstallReady) "Install later" else "Download later",
                                            color = Color(0xFFA3A3A7)
                                        )
                                    }
                                    if (isInstallReady) {
                                        TextButton(
                                            onClick = {
                                                downloadedApkFile?.delete()
                                                downloadedApkFile = null
                                                downloadedBytes = 0L
                                                totalBytes = 0L
                                                downloadStage = UpdateDownloadStage.IDLE
                                            }
                                        ) {
                                            Text("Delete download", color = Color(0xFFF28B82))
                                        }
                                    } else {
                                        TextButton(
                                            onClick = {
                                                onIgnoreVersion(upd.latestVersion)
                                                onBack()
                                            }
                                        ) {
                                            Text("Ignore this update", color = Color(0xFF9AA0A6))
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(20.dp))
                    }
                }

                effectiveStatus is UpdateCheckResult.UpToDate -> {
                    val curVer = effectiveStatus.currentVersion.removePrefix("v").removePrefix("V")
                    val currentNotes = effectiveStatus.latestNotes.ifBlank {
                        "You are running the latest version of Kairo with all recent features and fixes."
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF81C995),
                                modifier = Modifier.size(30.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Kairo $curVer",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFFFFF),
                                    modifier = Modifier.combinedClickable(
                                        onClick = {},
                                        onLongClick = {
                                            previewUpdate = UpdateCheckResult.UpdateAvailable(
                                                currentVersion = effectiveStatus.currentVersion,
                                                latestVersion = "v1.5.1-preview",
                                                releaseUrl = "https://github.com/DaDevMikey/Kairo/releases/latest",
                                                apkUrl = "https://github.com/DaDevMikey/Kairo/releases/download/v1.4.1/Kairo-v1.4.1.apk",
                                                releaseNotes = "### Preview Update\n- One UI-style Software Update page\n- In-app APK download with live progress & unknown-apps installer\n- Kairo sparkle icon action menu with first-time tooltip\n- Plugin categories, signing verification, and Source Code links"
                                            )
                                        }
                                    )
                                )
                                Text(
                                    text = "Your Kairo is up to date",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF81C995)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(176.dp)
                                .clip(RoundedCornerShape(palette.cornerDp.dp))
                                .oneUiSurfaceRim(palette.cornerDp.dp)
                        ) {
                            Image(
                                painter = painterResource(R.drawable.kairo_update_banner),
                                contentDescription = "Kairo $curVer banner",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Surface(
                            color = palette.surface,
                            shape = RoundedCornerShape(palette.cornerDp.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .oneUiSurfaceRim(palette.cornerDp.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "What's in v$curVer",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accent
                                )
                                RichResponseText(
                                    text = currentNotes,
                                    textColor = Color(0xFFE3E3E3),
                                    isStreaming = false
                                )
                            }
                        }

                        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                            Text("Done")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = {
                                previewUpdate = null
                                onCheckUpdates()
                            }) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Check again")
                            }
                            TextButton(onClick = {
                                val tagVer = if (curVer.startsWith("v")) curVer else "v$curVer"
                                previewUpdate = UpdateCheckResult.UpdateAvailable(
                                    currentVersion = effectiveStatus.currentVersion,
                                    latestVersion = tagVer,
                                    releaseUrl = "https://github.com/DaDevMikey/Kairo/releases/tag/$tagVer",
                                    apkUrl = "https://github.com/DaDevMikey/Kairo/releases/download/$tagVer/Kairo-$tagVer.apk",
                                    releaseNotes = currentNotes
                                )
                            }) {
                                Text("Reinstall current version", color = Color(0xFFA3A3A7))
                            }
                        }

                        Spacer(Modifier.height(20.dp))
                    }
                }

                else -> {
                    val reason = (effectiveStatus as? UpdateCheckResult.Unavailable)?.reason ?: "Unable to check for updates."
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFF28B82),
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "Update check unavailable",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFFFFFFF)
                            )
                            Text(
                                text = reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFA3A3A7)
                            )
                            Button(onClick = onCheckUpdates, modifier = Modifier.fillMaxWidth(0.7f)) {
                                Text("Retry")
                            }
                            TextButton(onClick = { onOpenUrl("https://github.com/DaDevMikey/Kairo/releases") }) {
                                Text("Open GitHub Releases")
                            }
                        }
                    }
                }
            }
        }
    }
}
