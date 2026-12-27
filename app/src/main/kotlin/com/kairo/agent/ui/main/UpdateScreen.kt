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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import com.kairo.agent.ui.components.KairoLinearProgressIndicator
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kairo.agent.R
import com.kairo.agent.ui.components.ExternalAccessKind
import com.kairo.agent.ui.components.ExternalAccessRequest
import com.kairo.agent.ui.components.ExternalAccessWarningDialog
import com.kairo.agent.ui.components.requestExternalAccessOrRun
import com.kairo.agent.ui.components.KairoButton as Button
import com.kairo.agent.ui.components.KairoCircularProgressIndicator as CircularProgressIndicator
import com.kairo.agent.ui.components.KairoIcon as Icon
import com.kairo.agent.ui.components.KairoOutlinedButton as OutlinedButton
import com.kairo.agent.ui.components.KairoSurface as Surface
import com.kairo.agent.ui.components.RichResponseText
import com.kairo.agent.ui.components.kairoCornerShape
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

@OptIn(ExperimentalMaterial3Api::class)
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
    val oneUi = LocalSesl9Enabled.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val checker = remember(context) { UpdateChecker(context) }

    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val successColor = Color(0xFF81C995)
    val warningColor = Color(0xFFFFB74D)
    val errorColor = MaterialTheme.colorScheme.error
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val cardShape = kairoCornerShape(palette.cornerDp.dp)

    val failedInstallerMsg = stringResource(R.string.update_failed_installer)
    val failedDownloadMsg = stringResource(R.string.update_failed_download)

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

    var previewUpdate by remember { mutableStateOf<UpdateCheckResult.UpdateAvailable?>(null) }
    val effectiveStatus = previewUpdate ?: updateStatus
    var pendingExternalAccess by remember { mutableStateOf<ExternalAccessRequest?>(null) }

    pendingExternalAccess?.let { req ->
        ExternalAccessWarningDialog(
            request = req,
            onDismiss = { pendingExternalAccess = null }
        )
    }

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
            .statusBarsPadding()
            .then(if (oneUi) Modifier.nestedScroll(scrollBehavior.nestedScrollConnection) else Modifier)
    ) {
        if (oneUi) {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.update_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.bg,
                    scrolledContainerColor = palette.bg,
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
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = onSurface
                    )
                }
                Text(
                    text = stringResource(R.string.update_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface
                )
            }
        }

        val phaseKey = when {
            isChecking -> "checking"
            effectiveStatus == null -> "idle"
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
                key == "idle" -> {
                    val curVer = checker.currentVersionName().removePrefix("v").removePrefix("V")
                    val offlineNotes = stringResource(R.string.whats_new_fallback_body, curVer)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Surface(
                            color = palette.surface,
                            shape = cardShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .oneUiSurfaceRim(palette.cornerDp.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.Language, contentDescription = null, tint = palette.accent)
                                    Text(
                                        text = stringResource(R.string.update_manual_privacy_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = onSurface
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.update_manual_privacy_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.update_current_version_fmt, curVer),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.accent
                                )
                                Button(
                                    onClick = {
                                        requestExternalAccessOrRun(
                                            context,
                                            ExternalAccessRequest(
                                                kind = ExternalAccessKind.UPDATE_CHECK,
                                                urlOrHost = UpdateChecker.LATEST_RELEASE_API,
                                                onConfirm = onCheckUpdates
                                            )
                                        ) { pendingExternalAccess = it }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.update_manual_check_btn))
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
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.release_notes_bundled_title, curVer),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accent
                                )
                                RichResponseText(text = offlineNotes, textColor = onSurface, isStreaming = false)
                            }
                        }
                    }
                }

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
                                text = stringResource(R.string.update_checking),
                                color = onSurface,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = stringResource(R.string.update_current_version_fmt, checker.currentVersionName()),
                                color = onSurfaceVariant,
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
                        if (!context.packageManager.canRequestPackageInstalls()) {
                            downloadStage = UpdateDownloadStage.NEED_PERMISSION
                            val permIntent = Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${context.packageName}")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(permIntent) }
                            return
                        }
                        checker.launchApkInstaller(
                            targetFile = file,
                            expectedPackageName = context.packageName,
                            expectedVersionName = upd.latestVersion
                        ).onFailure { err ->
                            downloadError = err.localizedMessage ?: failedInstallerMsg
                            downloadStage = UpdateDownloadStage.ERROR
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.about_app_name) + " " + displayVer,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = onSurface
                            )
                            val readyStateLabel = stringResource(
                                if (isInstallReady) R.string.update_ready_install else R.string.update_ready_download
                            )
                            Text(
                                text = stringResource(R.string.update_status_line, upd.currentVersion, readyStateLabel),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isInstallReady) successColor else onSurfaceVariant
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(176.dp)
                                .clip(cardShape)
                                .oneUiSurfaceRim(palette.cornerDp.dp)
                        ) {
                            Image(
                                painter = painterResource(R.drawable.kairo_update_banner),
                                contentDescription = stringResource(R.string.update_banner_cd, displayVer),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Surface(
                            color = palette.surface,
                            shape = cardShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .oneUiSurfaceRim(palette.cornerDp.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.update_whats_new_in, displayVer),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accent
                                )
                                RichResponseText(
                                    text = upd.releaseNotes.ifBlank { stringResource(R.string.update_notes_fallback) },
                                    textColor = onSurface,
                                    isStreaming = false
                                )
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
                                                requestExternalAccessOrRun(
                                                    context,
                                                    ExternalAccessRequest(
                                                        kind = ExternalAccessKind.APK_DOWNLOAD,
                                                        urlOrHost = url,
                                                        onConfirm = {
                                                            downloadStage = UpdateDownloadStage.DOWNLOADING
                                                            downloadedBytes = 0L
                                                            totalBytes = 0L
                                                            downloadError = null
                                                            com.kairo.agent.update.PendingUpdateTracker.recordPendingDownload(
                                                                context,
                                                                context.packageName,
                                                                upd.latestVersion
                                                            )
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
                                                                        downloadError = err.localizedMessage ?: failedDownloadMsg
                                                                        downloadStage = UpdateDownloadStage.ERROR
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    )
                                                ) { pendingExternalAccess = it }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(stringResource(R.string.update_download_btn))
                                        }
                                    }

                                    UpdateDownloadStage.DOWNLOADING -> {
                                        val pct = (rawProgress * 100f).toInt()
                                        val activeLocale = LocalConfiguration.current.locales[0]
                                        val dlMb = String.format(activeLocale, "%.1f", downloadedBytes / (1024f * 1024f))
                                        val totalMb = String.format(activeLocale, "%.1f", totalBytes / (1024f * 1024f))
                                        Text(
                                            text = if (totalBytes > 0L) {
                                                stringResource(R.string.update_downloading_pct, pct, dlMb, totalMb)
                                            } else {
                                                stringResource(R.string.update_downloading_mb, dlMb)
                                            },
                                            color = onSurface,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (totalBytes > 0L) {
                                            KairoLinearProgressIndicator(
                                                progress = { animatedProgress },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(8.dp)
                                                    .clip(RoundedCornerShape(4.dp)),
                                                color = palette.accent,
                                                trackColor = trackColor
                                            )
                                        } else {
                                            LinearProgressIndicator(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(8.dp)
                                                    .clip(RoundedCornerShape(4.dp)),
                                                color = palette.accent,
                                                trackColor = trackColor
                                            )
                                        }
                                    }

                                    UpdateDownloadStage.DOWNLOADED -> {
                                        Text(
                                            text = stringResource(R.string.update_downloaded_ready),
                                            color = successColor,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Button(
                                            onClick = { downloadedApkFile?.let(::triggerInstall) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(stringResource(R.string.update_install_now))
                                        }
                                    }

                                    UpdateDownloadStage.NEED_PERMISSION -> {
                                        Text(
                                            text = stringResource(R.string.update_allow_unknown_apps),
                                            color = warningColor,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Button(
                                            onClick = { downloadedApkFile?.let(::triggerInstall) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(stringResource(R.string.update_install_now))
                                        }
                                    }

                                    UpdateDownloadStage.ERROR -> {
                                        Text(
                                            text = downloadError ?: failedDownloadMsg,
                                            color = errorColor,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Button(
                                            onClick = { downloadStage = UpdateDownloadStage.IDLE },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(stringResource(R.string.update_retry))
                                        }
                                        OutlinedButton(
                                            onClick = { onOpenUrl(upd.releaseUrl) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(stringResource(R.string.update_open_github))
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    TextButton(onClick = onBack) {
                                        Text(
                                            text = stringResource(if (isInstallReady) R.string.update_install_later else R.string.update_download_later),
                                            color = onSurfaceVariant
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
                                            Text(stringResource(R.string.update_delete_download), color = errorColor)
                                        }
                                    } else {
                                        TextButton(
                                            onClick = {
                                                onIgnoreVersion(upd.latestVersion)
                                                onBack()
                                            }
                                        ) {
                                            Text(stringResource(R.string.update_ignore), color = onSurfaceVariant)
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
                        stringResource(R.string.update_notes_latest_fallback)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = successColor,
                                modifier = Modifier.size(30.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.about_app_name) + " " + curVer,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = onSurface
                                )
                                Text(
                                    text = stringResource(R.string.update_up_to_date_sub),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = successColor
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(176.dp)
                                .clip(cardShape)
                                .oneUiSurfaceRim(palette.cornerDp.dp)
                        ) {
                            Image(
                                painter = painterResource(R.drawable.kairo_update_banner),
                                contentDescription = stringResource(R.string.update_banner_cd, curVer),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Surface(
                            color = palette.surface,
                            shape = cardShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .oneUiSurfaceRim(palette.cornerDp.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.update_whats_in_current, curVer),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accent
                                )
                                RichResponseText(
                                    text = currentNotes,
                                    textColor = onSurface,
                                    isStreaming = false
                                )
                            }
                        }

                        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.update_done))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = {
                                previewUpdate = null
                                requestExternalAccessOrRun(
                                    context,
                                    ExternalAccessRequest(
                                        kind = ExternalAccessKind.UPDATE_CHECK,
                                        urlOrHost = UpdateChecker.LATEST_RELEASE_API,
                                        onConfirm = onCheckUpdates
                                    )
                                ) { pendingExternalAccess = it }
                            }) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.update_check_again))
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
                                Text(stringResource(R.string.update_reinstall_current), color = onSurfaceVariant)
                            }
                        }

                        Spacer(Modifier.height(20.dp))
                    }
                }

                else -> {
                    val reason = (effectiveStatus as? UpdateCheckResult.Unavailable)?.reason
                        ?: stringResource(R.string.update_unavailable_reason_fallback)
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
                                tint = errorColor,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = stringResource(R.string.update_unavailable_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = onSurface
                            )
                            Text(
                                text = reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    requestExternalAccessOrRun(
                                        context,
                                        ExternalAccessRequest(
                                            kind = ExternalAccessKind.UPDATE_CHECK,
                                            urlOrHost = UpdateChecker.LATEST_RELEASE_API,
                                            onConfirm = onCheckUpdates
                                        )
                                    ) { pendingExternalAccess = it }
                                },
                                modifier = Modifier.fillMaxWidth(0.7f)
                            ) {
                                Text(stringResource(R.string.update_retry))
                            }
                            TextButton(onClick = { onOpenUrl("https://github.com/DaDevMikey/Kairo/releases") }) {
                                Text(stringResource(R.string.btn_open_github_releases))
                            }
                        }
                    }
                }
            }
        }
    }
}
