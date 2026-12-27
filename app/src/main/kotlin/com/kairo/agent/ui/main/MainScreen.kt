package com.kairo.agent.ui.main

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.FloorsClimbedRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import com.kairo.agent.AboutActivity
import com.kairo.agent.R
import com.kairo.agent.ui.theme.oneUiSurfaceRim
import com.kairo.agent.agent.AgentPersona
import com.kairo.agent.agent.AndroidAgentTools
import com.kairo.agent.agent.ScreenContextHolder
import com.kairo.agent.data.AgentSettings
import com.kairo.agent.data.AgentSettingsStore
import com.kairo.agent.data.AttachedDocumentContext
import com.kairo.agent.data.ChatExportFormatter
import com.kairo.agent.data.ChatHistoryStore
import com.kairo.agent.data.ChatRecord
import com.kairo.agent.data.CustomMacro
import com.kairo.agent.data.EngineBackendMode
import com.kairo.agent.data.ExportFormat
import com.kairo.agent.data.LocalDocumentExtractor
import com.kairo.agent.data.MacroStore
import com.kairo.agent.data.MemoryStore
import com.kairo.agent.data.PluginManager
import com.kairo.agent.engine.CompatibilityChecker
import com.kairo.agent.engine.ModelAvailability
import com.kairo.agent.remote.KairoRemoteBridge
import com.kairo.agent.service.WakeWordService
import com.kairo.agent.ui.components.ExternalAccessKind
import com.kairo.agent.ui.components.ExternalAccessRequest
import com.kairo.agent.ui.components.ExternalAccessWarningDialog
import com.kairo.agent.ui.components.GemmASparkleIcon
import com.kairo.agent.ui.components.KairoAlertDialog as AlertDialog
import com.kairo.agent.ui.components.KairoButton as Button
import com.kairo.agent.ui.components.KairoFilledTonalButton as FilledTonalButton
import com.kairo.agent.ui.components.KairoFilterChip as FilterChip
import com.kairo.agent.ui.components.KairoIcon as Icon
import com.kairo.agent.ui.components.KairoSurface as Surface
import com.kairo.agent.ui.components.LandingBlurText
import com.kairo.agent.ui.components.ListeningWaveformIndicator
import com.kairo.agent.ui.components.ReactiveAuroraBackground
import com.kairo.agent.ui.components.ToolConfirmationDialog
import com.kairo.agent.ui.components.animatedAiBorder
import com.kairo.agent.ui.components.kairoCornerShape
import com.kairo.agent.ui.components.rememberFoldablePosture
import com.kairo.agent.ui.components.rememberPluginRevision
import com.kairo.agent.ui.components.requestExternalAccessOrRun
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.kairo.agent.ui.onboarding.OnboardingScreen
import com.kairo.agent.ui.overlay.labelRes
import com.kairo.agent.ui.theme.GemmATheme
import com.kairo.agent.ui.theme.LocalKairoPalette
import com.kairo.agent.ui.theme.LocalSesl9Enabled
import com.kairo.agent.update.UpdateChecker
import com.kairo.agent.voice.VoiceController
import dev.oneuiproject.oneui.R as OneUiR
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

internal enum class MainRoute {
    CHAT,
    SETTINGS,
    UPDATES
}

@Composable
fun MainScreen(
    onItemClick: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    requestedSettingsCategory: SettingsCategory? = null,
    onSettingsCategoryConsumed: () -> Unit = {},
    requestedDebugAction: String? = null,
    onDebugActionConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    var pendingExternalAccess by remember { mutableStateOf<ExternalAccessRequest?>(null) }

    pendingExternalAccess?.let { req ->
        ExternalAccessWarningDialog(
            request = req,
            onDismiss = { pendingExternalAccess = null }
        )
    }

    fun requestOpenExternalUrl(url: String) {
        requestExternalAccessOrRun(
            context,
            ExternalAccessRequest(
                kind = ExternalAccessKind.EXTERNAL_LINK,
                urlOrHost = url,
                onConfirm = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                }
            )
        ) { pendingExternalAccess = it }
    }

    val viewModel: MainScreenViewModel = viewModel {
        MainScreenViewModel.create(context)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val wakeWordRunning by WakeWordService.isRunning.collectAsStateWithLifecycle()

    val voiceController = remember(context) {
        VoiceController(context) { spoken ->
            viewModel.sendPrompt(spoken)
        }
    }
    val voiceState by voiceController.state.collectAsStateWithLifecycle()
    val speechUnavailableMsg = stringResource(R.string.speech_unavailable_toast)
    val micDisabledMsg = stringResource(R.string.conn_mic_disabled_msg)
    val stoppedStatusMsg = stringResource(R.string.generation_stopped_status)

    LaunchedEffect(voiceState.voiceError) {
        voiceState.voiceError?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val speechIntentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
            .orEmpty()
        if (spoken.isNotEmpty()) {
            viewModel.sendPrompt(spoken)
        }
    }

    DisposableEffect(voiceController) {
        val mainHandler = Handler(Looper.getMainLooper())
        KairoRemoteBridge.speakText = { text ->
            mainHandler.post {
                voiceController.setTtsEnabled(true)
                voiceController.speakIfEnabled(text)
            }
        }
        onDispose {
            KairoRemoteBridge.speakText = null
            voiceController.release()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) voiceController.toggleListening()
    }

    val onboardingMicPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.runCompatibilityChecks()
    }

    val wakePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micOk) WakeWordService.start(context)
    }

    val healthPermissions = remember {
        setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(RestingHeartRateRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
            HealthPermission.getReadPermission(DistanceRecord::class),
            HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
            HealthPermission.getReadPermission(HydrationRecord::class),
            HealthPermission.getReadPermission(FloorsClimbedRecord::class),
            HealthPermission.getReadPermission(ExerciseSessionRecord::class)
        )
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.runCompatibilityChecks()
    }
    val callPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.runCompatibilityChecks()
    }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.runCompatibilityChecks()
    }
    val healthPermissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) {
        viewModel.runCompatibilityChecks()
    }

    var attachedImage by remember { mutableStateOf<Bitmap?>(null) }
    var attachedDocument by remember { mutableStateOf<AttachedDocumentContext?>(null) }
    var pendingExportText by remember { mutableStateOf<String?>(null) }
    val rootScope = rememberCoroutineScope()
    val exportSavedMsg = stringResource(R.string.export_saved_toast)
    val docLoadFailedMsg = stringResource(R.string.doc_load_failed_toast)

    val imagePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            rootScope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    ScreenContextHolder.decodeBitmapFromUri(context, uri)
                }
                if (decoded != null) attachedImage = decoded
            }
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            rootScope.launch {
                val extracted = withContext(Dispatchers.IO) {
                    LocalDocumentExtractor.extractFromUri(context, uri, incognito = state.incognitoMode)
                }
                if (extracted != null) {
                    attachedDocument = extracted
                    if (attachedImage == null && extracted.previewBitmap != null) {
                        attachedImage = extracted.previewBitmap
                    }
                } else {
                    Toast.makeText(context, docLoadFailedMsg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val exportMarkdownLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        val content = pendingExportText
        pendingExportText = null
        if (uri != null && content != null) {
            rootScope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(content.toByteArray(Charsets.UTF_8))
                        } != null
                    }.getOrDefault(false)
                }
                if (saved) Toast.makeText(context, exportSavedMsg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val content = pendingExportText
        pendingExportText = null
        if (uri != null && content != null) {
            rootScope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(content.toByteArray(Charsets.UTF_8))
                        } != null
                    }.getOrDefault(false)
                }
                if (saved) Toast.makeText(context, exportSavedMsg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.reloadSettings()
        viewModel.verifyPendingUpdatesOnForeground(context)
        viewModel.consumeOverlayHandoff()
        viewModel.refreshChats()
        viewModel.refreshMemories()
        viewModel.runCompatibilityChecks()
        viewModel.maybeCheckPluginUpdates(isStartup = false)
        onPauseOrDispose {}
    }

    AnimatedContent(
        targetState = state.settings.hasCompletedOnboarding,
        transitionSpec = {
            (slideInVertically(tween(340, easing = FastOutSlowInEasing)) { it / 16 } + fadeIn(tween(340))) togetherWith
                fadeOut(tween(220))
        },
        label = "onboarding_to_main"
    ) { onboarded ->
        if (!onboarded) {
            OnboardingScreen(
                availability = state.availability,
                availableAiCoreModels = state.availableAiCoreModels,
                settings = state.settings,
                compatibilityReport = state.compatibilityReport,
                isCheckingCompatibility = state.isCheckingCompatibility,
                healthConnectGranted = state.healthConnectGranted,
                onRunChecks = viewModel::runCompatibilityChecks,
                onDownloadModel = viewModel::downloadModel,
                onUpdateSettings = viewModel::updateSettings,
                onGrantMic = { onboardingMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                onGrantLocation = {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                },
                onGrantContacts = { contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
                onGrantCall = { callPermissionLauncher.launch(Manifest.permission.CALL_PHONE) },
                onGrantHealthConnect = {
                    if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
                        healthPermissionLauncher.launch(healthPermissions)
                    } else {
                        requestOpenExternalUrl("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata")
                    }
                },
                onOpenNotificationAccess = { runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } },
                onOpenAssistantSettings = { openDefaultAssistantSettings(context) },
                onComplete = { name ->
                    val pkg = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
                    val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        pkg?.longVersionCode?.toInt() ?: 1
                    } else {
                        @Suppress("DEPRECATION")
                        pkg?.versionCode ?: 1
                    }
                    context.getSharedPreferences("kairo_ui_prefs", Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean("pending_intro_tour", true)
                        .putInt("last_seen_version_code", vCode)
                        .apply()
                    viewModel.completeOnboarding(name)
                }
            )
        } else {
            MainScreenContent(
                state = state,
                isListening = voiceState.isListening,
                rmsDb = voiceState.rmsDb,
                partialTranscript = voiceState.partialText,
                wakeWordEnabled = wakeWordRunning,
                attachedImage = attachedImage,
                attachedDocument = attachedDocument,
                onPickImage = {
                    imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onPickDocument = {
                    documentPickerLauncher.launch(
                        arrayOf("application/pdf", "text/*", "application/json", "application/xml")
                    )
                },
                onClearImage = { attachedImage = null },
                onClearDocument = { attachedDocument = null },
                onSendPrompt = { prompt ->
                    val img = attachedImage
                    val doc = attachedDocument
                    attachedImage = null
                    attachedDocument = null
                    val docCtx = doc?.let { "[Attached Document: ${it.fileName}]\n${it.extractedText}" }
                    viewModel.sendPrompt(prompt, img, documentContext = docCtx)
                },
                onThinkHarder = { prompt ->
                    viewModel.sendPrompt(prompt, thinkHarder = true)
                },
                onStopGeneration = { viewModel.stopGeneration(stoppedStatusMsg) },
                onReloadSettings = viewModel::reloadSettings,
                onSaveMacro = viewModel::saveMacro,
                onDeleteMacro = viewModel::deleteMacro,
                onExportActiveChat = { format ->
                    val turns = state.activeTurns
                    if (turns.isNotEmpty()) {
                        val title = turns.first().prompt.take(40)
                        val body = when (format) {
                            ExportFormat.MARKDOWN -> ChatExportFormatter.formatConversationAsMarkdown(title, turns)
                            ExportFormat.JSON -> ChatExportFormatter.formatConversationAsJson(title, turns)
                        }
                        pendingExportText = body
                        val fileName = "kairo-chat.${format.extension}"
                        if (format == ExportFormat.MARKDOWN) exportMarkdownLauncher.launch(fileName)
                        else exportJsonLauncher.launch(fileName)
                    }
                },
                onExportSavedChat = { record, format ->
                    pendingExportText = ChatExportFormatter.formatSavedRecord(record, format)
                    val fileName = "kairo-chat-${record.id.take(8)}.${format.extension}"
                    if (format == ExportFormat.MARKDOWN) exportMarkdownLauncher.launch(fileName)
                    else exportJsonLauncher.launch(fileName)
                },
                onExportMemories = { format ->
                    if (state.memories.isNotEmpty()) {
                        pendingExportText = ChatExportFormatter.formatMemories(state.memories, format)
                        val fileName = "kairo-memories.${format.extension}"
                        if (format == ExportFormat.MARKDOWN) exportMarkdownLauncher.launch(fileName)
                        else exportJsonLauncher.launch(fileName)
                    }
                },
                onSelectPersona = viewModel::selectPersona,
                onUpdateSettings = viewModel::updateSettings,
                onToggleIncognito = viewModel::toggleIncognitoMode,
                onRunCompatibilityChecks = viewModel::runCompatibilityChecks,
                onNewChat = {
                    attachedImage = null
                    attachedDocument = null
                    viewModel.startNewChat(incognito = false)
                },
                onNewIncognitoChat = {
                    attachedImage = null
                    attachedDocument = null
                    viewModel.startNewChat(incognito = true)
                },
                onRegenerateTurn = viewModel::regenerateTurn,
                onSelectTurnVersion = viewModel::selectTurnVersion,
                onSelectChat = viewModel::loadChatIntoView,
                onDeleteChat = viewModel::deleteChat,
                onClearChats = viewModel::clearChats,
                onAddMemory = viewModel::addMemory,
                onDeleteMemory = viewModel::deleteMemory,
                onClearMemories = viewModel::clearMemories,
                onToggleWakeWord = { enable ->
                    if (!enable) {
                        WakeWordService.stop(context)
                    } else if ("mic" in state.settings.disabledConnections) {
                        Toast.makeText(context, micDisabledMsg, Toast.LENGTH_SHORT).show()
                    } else {
                        val needed = buildList {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                                add(Manifest.permission.RECORD_AUDIO)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        if (needed.isEmpty()) WakeWordService.start(context)
                        else wakePermissionLauncher.launch(needed.toTypedArray())
                    }
                },
                onRefreshStatus = viewModel::refreshStatus,
                onDownloadModel = viewModel::downloadModel,
                onWarmupModel = viewModel::warmupModel,
                onCheckUpdates = viewModel::checkForUpdates,
                onCheckPluginUpdates = { viewModel.checkPluginUpdates(isBackground = false) },
                onFetchReleaseNotes = viewModel::fetchReleaseNotes,
                onOpenUrl = ::requestOpenExternalUrl,
                onMicClick = {
                    if ("mic" in state.settings.disabledConnections) {
                        Toast.makeText(context, micDisabledMsg, Toast.LENGTH_SHORT).show()
                    } else {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            if (wakeWordRunning) WakeWordService.stop(context)
                            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                                voiceController.toggleListening()
                            } else {
                                val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                }
                                runCatching { speechIntentLauncher.launch(speechIntent) }
                                    .onFailure {
                                        Toast.makeText(context, speechUnavailableMsg, Toast.LENGTH_SHORT).show()
                                    }
                            }
                        }
                    }
                },
                onSpeakResponse = { text ->
                    voiceController.setTtsEnabled(true)
                    voiceController.speakIfEnabled(text)
                },
                onGrantContacts = { contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
                onGrantLocation = {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                },
                onGrantCall = { callPermissionLauncher.launch(Manifest.permission.CALL_PHONE) },
                onGrantHealthConnect = {
                    if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
                        healthPermissionLauncher.launch(healthPermissions)
                    } else {
                        requestOpenExternalUrl("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata")
                    }
                },
                onOpenNotificationAccess = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                },
                onOpenAssistantSettings = { openDefaultAssistantSettings(context) },
                requestedSettingsCategory = requestedSettingsCategory,
                onSettingsCategoryConsumed = onSettingsCategoryConsumed,
                requestedDebugAction = requestedDebugAction,
                onDebugActionConsumed = onDebugActionConsumed,
                modifier = modifier
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun MainScreenContent(
    state: GemmAHomeState,
    isListening: Boolean,
    rmsDb: Float = 0f,
    partialTranscript: String,
    wakeWordEnabled: Boolean,
    attachedImage: Bitmap? = null,
    attachedDocument: AttachedDocumentContext? = null,
    onPickImage: () -> Unit = {},
    onPickDocument: () -> Unit = {},
    onClearImage: () -> Unit = {},
    onClearDocument: () -> Unit = {},
    onSendPrompt: (String) -> Unit,
    onThinkHarder: (String) -> Unit = {},
    onStopGeneration: () -> Unit = {},
    onReloadSettings: () -> Unit = {},
    onSaveMacro: (CustomMacro) -> Unit = {},
    onDeleteMacro: (String) -> Unit = {},
    onExportActiveChat: (ExportFormat) -> Unit = {},
    onExportSavedChat: (ChatRecord, ExportFormat) -> Unit = { _, _ -> },
    onExportMemories: (ExportFormat) -> Unit = {},
    onSelectPersona: (AgentPersona) -> Unit = {},
    onUpdateSettings: (AgentSettings) -> Unit = {},
    onToggleIncognito: () -> Unit = {},
    onRunCompatibilityChecks: () -> Unit = {},
    onNewChat: () -> Unit,
    onNewIncognitoChat: () -> Unit = {},
    onRegenerateTurn: (Int) -> Unit = {},
    onSelectTurnVersion: (Int, Int) -> Unit = { _, _ -> },
    onSelectChat: (ChatRecord) -> Unit,
    onDeleteChat: (String) -> Unit = {},
    onClearChats: () -> Unit,
    onAddMemory: (String) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onClearMemories: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onRefreshStatus: () -> Unit,
    onDownloadModel: () -> Unit,
    onWarmupModel: () -> Unit,
    onCheckUpdates: () -> Unit = {},
    onCheckPluginUpdates: () -> Unit = {},
    onFetchReleaseNotes: () -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    onMicClick: () -> Unit,
    onSpeakResponse: (String) -> Unit = {},
    onGrantContacts: () -> Unit = {},
    onGrantLocation: () -> Unit = {},
    onGrantCall: () -> Unit = {},
    onGrantHealthConnect: () -> Unit = {},
    onOpenNotificationAccess: () -> Unit = {},
    onOpenAssistantSettings: () -> Unit,
    requestedSettingsCategory: SettingsCategory? = null,
    onSettingsCategoryConsumed: () -> Unit = {},
    requestedDebugAction: String? = null,
    onDebugActionConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalKairoPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val errorRed = MaterialTheme.colorScheme.error
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val listState = rememberLazyListState()
    val drawerScrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    var pendingNetworkRequest by remember { mutableStateOf<ExternalAccessRequest?>(null) }

    pendingNetworkRequest?.let { req ->
        ExternalAccessWarningDialog(
            request = req,
            onDismiss = {
                pendingNetworkRequest = null
                onReloadSettings()
            }
        )
    }

    var activeRoute by rememberSaveable { mutableStateOf(MainRoute.CHAT) }
    var settingsInitialCategory by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    LaunchedEffect(requestedSettingsCategory) {
        if (requestedSettingsCategory != null) {
            context.startActivity(
                Intent(context, com.kairo.agent.SettingsActivity::class.java)
                    .putExtra(com.kairo.agent.SettingsActivity.EXTRA_CATEGORY, requestedSettingsCategory.name)
            )
            onSettingsCategoryConsumed()
        }
    }
    var draft by rememberSaveable { mutableStateOf("") }
    var greetingSeed by rememberSaveable { mutableIntStateOf(0) }

    var showModelSheet by remember { mutableStateOf(false) }
    var showMemorySheet by remember { mutableStateOf(false) }
    var showConnectionsSheet by remember { mutableStateOf(false) }
    var showReleaseNotesSheet by remember { mutableStateOf(false) }
    var liveSheetFraction by remember { mutableStateOf(0f) }
    var sparkleTaps by remember { mutableIntStateOf(0) }
    var pendingDeleteChat by remember { mutableStateOf<ChatRecord?>(null) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    var showQuickActions by remember { mutableStateOf(false) }
    var showManageMacrosDialog by remember { mutableStateOf(false) }

    if (showManageMacrosDialog) {
        ManageMacrosDialog(
            macros = state.customMacros,
            onSaveMacro = onSaveMacro,
            onDeleteMacro = onDeleteMacro,
            onDismiss = { showManageMacrosDialog = false }
        )
    }

    val agentQuickActions = listOf(
        stringResource(R.string.qa_catchup) to stringResource(R.string.qa_catchup_prompt),
        stringResource(R.string.qa_health) to stringResource(R.string.qa_health_prompt),
        stringResource(R.string.qa_alarm) to stringResource(R.string.qa_alarm_prompt),
        stringResource(R.string.qa_flashlight) to stringResource(R.string.qa_flashlight_prompt),
        stringResource(R.string.qa_battery_short) to stringResource(R.string.qa_battery_prompt),
        stringResource(R.string.qa_call) to stringResource(R.string.qa_call_prompt),
        stringResource(R.string.qa_text) to stringResource(R.string.qa_text_prompt),
        stringResource(R.string.qa_send_image) to stringResource(R.string.qa_send_image_prompt),
        stringResource(R.string.qa_remember) to stringResource(R.string.qa_remember_prompt)
    )

    var showIntroTour by remember {
        mutableStateOf(
            context.getSharedPreferences("kairo_ui_prefs", Context.MODE_PRIVATE)
                .getBoolean("pending_intro_tour", false)
        )
    }
    var introTourStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(requestedDebugAction) {
        when (requestedDebugAction) {
            com.kairo.agent.MainActivity.DEBUG_ACTION_REPLAY_TOUR -> {
                activeRoute = MainRoute.CHAT
                introTourStep = 0
                showIntroTour = true
                onDebugActionConsumed()
            }
            com.kairo.agent.MainActivity.DEBUG_ACTION_RERUN_SETUP -> {
                onReloadSettings()
                onDebugActionConsumed()
            }
        }
    }

    val pkgInfo = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
    }
    val currentVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pkgInfo?.longVersionCode?.toInt() ?: 1
    } else {
        @Suppress("DEPRECATION")
        pkgInfo?.versionCode ?: 1
    }
    val currentVersionName = pkgInfo?.versionName ?: "1.6.0"
    var showWhatsNewDialog by remember {
        val prefs = context.getSharedPreferences("kairo_ui_prefs", Context.MODE_PRIVATE)
        val lastCode = prefs.getInt("last_seen_version_code", -1)
        mutableStateOf(lastCode != currentVersionCode && state.settings.hasCompletedOnboarding)
    }

    if (showWhatsNewDialog) {
        val matchingRemoteNotes = state.releaseNotes
            .firstOrNull { it.tagName.equals("v$currentVersionName", ignoreCase = true) }
            ?.body
            ?.takeIf { it.isNotBlank() }
        val latestNotes = matchingRemoteNotes ?: stringResource(R.string.whats_new_fallback_body, currentVersionName)
        WhatsNewChangelogDialog(
            versionName = currentVersionName,
            changelogMarkdown = latestNotes,
            onDismiss = {
                context.getSharedPreferences("kairo_ui_prefs", Context.MODE_PRIVATE)
                    .edit().putInt("last_seen_version_code", currentVersionCode).apply()
                showWhatsNewDialog = false
            }
        )
    }

    if (showIntroTour) {
        IntroTourDialog(
            step = introTourStep,
            onStepChange = { introTourStep = it },
            onTryPrompt = { example -> draft = example },
            onDismiss = {
                context.getSharedPreferences("kairo_ui_prefs", Context.MODE_PRIVATE)
                    .edit().putBoolean("pending_intro_tour", false).apply()
                showIntroTour = false
                introTourStep = 0
            }
        )
    }

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            containerColor = palette.surface,
            titleContentColor = onSurface,
            textContentColor = onSurfaceVariant,
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = errorRed) },
            title = { Text(stringResource(R.string.clear_all_chats_title), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.clear_all_chats_body, state.recentChats.size)) },
            confirmButton = {
                Button(onClick = {
                    onClearChats()
                    showClearAllConfirm = false
                }) { Text(stringResource(R.string.clear_all)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirm = false }) { Text(stringResource(R.string.cancel), color = onSurfaceVariant) }
            }
        )
    }

    pendingDeleteChat?.let { chatToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteChat = null },
            containerColor = palette.surface,
            titleContentColor = onSurface,
            textContentColor = onSurfaceVariant,
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = errorRed) },
            title = { Text(stringResource(R.string.delete_chat_title), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.delete_chat_body, chatToDelete.prompt.take(60))) },
            confirmButton = {
                Button(onClick = {
                    onDeleteChat(chatToDelete.id)
                    pendingDeleteChat = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteChat = null }) { Text(stringResource(R.string.cancel), color = onSurfaceVariant) }
            }
        )
    }

    state.pendingToolConfirmation?.let { pending ->
        ToolConfirmationDialog(
            toolName = pending.toolName,
            detail = pending.detail,
            kind = pending.kind,
            onDecision = pending.onDecision
        )
    }

    LaunchedEffect(drawerState.isOpen) {
        if (drawerState.isOpen) {
            keyboardController?.hide()
            focusManager.clearFocus()
            drawerScrollState.scrollTo(0)
        }
    }
    LaunchedEffect(partialTranscript) {
        if (partialTranscript.isNotEmpty()) draft = partialTranscript
    }
    var stickToBottom by remember { mutableStateOf(true) }
    var scrollToBottomNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(state.activeTurns.isEmpty()) {
        if (state.activeTurns.isEmpty()) {
            stickToBottom = true
            listState.scrollToItem(0)
        }
    }
    LaunchedEffect(state.activeTurns.size, state.activeTurns.lastOrNull()?.id) {
        if (state.activeTurns.isNotEmpty()) {
            stickToBottom = true
            scrollToBottomNonce++
        }
    }

    val anySheetOpen = showModelSheet || showMemorySheet || showConnectionsSheet || showReleaseNotesSheet
    LaunchedEffect(anySheetOpen) {
        if (!anySheetOpen) liveSheetFraction = 0f
    }

    val density = LocalDensity.current
    val drawerWidthPx = with(density) { 360.dp.toPx() }
    val drawerOffset = drawerState.currentOffset
    val drawerProgress = if (drawerOffset.isNaN()) {
        if (drawerState.isOpen) 1f else 0f
    } else {
        (1f + (drawerOffset / drawerWidthPx)).coerceIn(0f, 1f)
    }
    val fallbackSheetBlur by animateFloatAsState(
        targetValue = if (anySheetOpen) 12f else 0f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "sheet_blur"
    )
    val effectiveSheetBlur = if (anySheetOpen && liveSheetFraction > 0f) liveSheetFraction * 12f else fallbackSheetBlur
    val drawerBlur = if (activeRoute == MainRoute.CHAT) (drawerProgress * 14f).dp else 0.dp

    // Apply drawer blur only to the chat canvas inside ModalNavigationDrawer so the sheet itself stays sharp.
    Box(modifier = modifier.fillMaxSize().blur(effectiveSheetBlur.dp)) {
        AnimatedContent(
            targetState = activeRoute,
            transitionSpec = {
                fadeIn(tween(220)) togetherWith fadeOut(tween(180))
            },
            label = "main_route"
        ) { route ->
            when (route) {
                MainRoute.CHAT -> {
                    ChatHomeScaffold(
                        state = state,
                        draft = draft,
                        onDraftChange = { draft = it },
                        greetingSeed = greetingSeed,
                        onNextGreetingSeed = { greetingSeed++ },
                        sparkleTaps = sparkleTaps,
                        onSparkleTap = { sparkleTaps++ },
                        onResetSparkleTaps = { sparkleTaps = 0 },
                        showQuickActions = showQuickActions,
                        onToggleQuickActions = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showQuickActions = !showQuickActions
                        },
                        onHideQuickActions = { showQuickActions = false },
                        agentQuickActions = agentQuickActions,
                        isListening = isListening,
                        rmsDb = rmsDb,
                        wakeWordEnabled = wakeWordEnabled,
                        attachedImage = attachedImage,
                        attachedDocument = attachedDocument,
                        drawerState = drawerState,
                        drawerScrollState = drawerScrollState,
                        drawerBlur = drawerBlur,
                        listState = listState,
                        stickToBottom = stickToBottom,
                        scrollToBottomNonce = scrollToBottomNonce,
                        anySheetOpen = anySheetOpen,
                        onOpenModelSheet = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            showModelSheet = true
                        },
                        onOpenReleaseNotes = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            showReleaseNotesSheet = true
                        },
                        onOpenSettings = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            context.startActivity(Intent(context, com.kairo.agent.SettingsActivity::class.java))
                        },
                        onOpenManageMacros = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            showManageMacrosDialog = true
                        },
                        onRequestClearAllChats = { showClearAllConfirm = true },
                        onRequestDeleteChat = { pendingDeleteChat = it },
                        onExportActiveChat = onExportActiveChat,
                        onExportSavedChat = onExportSavedChat,
                        onPickImage = onPickImage,
                        onPickDocument = onPickDocument,
                        onClearImage = onClearImage,
                        onClearDocument = onClearDocument,
                        onSendPrompt = { promptText ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            stickToBottom = true
                            scrollToBottomNonce++
                            onSendPrompt(promptText)
                        },
                        onStickToBottomChange = { stickToBottom = it },
                        onThinkHarder = { promptText ->
                            stickToBottom = true
                            scrollToBottomNonce++
                            onThinkHarder(promptText)
                        },
                        onStopGeneration = onStopGeneration,
                        onSelectPersona = onSelectPersona,
                        onUpdateSettings = onUpdateSettings,
                        onNewChat = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            stickToBottom = true
                            onNewChat()
                        },
                        onNewIncognitoChat = {
                            stickToBottom = true
                            onNewIncognitoChat()
                        },
                        onRegenerateTurn = { idx ->
                            stickToBottom = true
                            scrollToBottomNonce++
                            onRegenerateTurn(idx)
                        },
                        onSelectTurnVersion = onSelectTurnVersion,
                        onSelectChat = { chat ->
                            stickToBottom = true
                            scrollToBottomNonce++
                            onSelectChat(chat)
                        },
                        onToggleWakeWord = onToggleWakeWord,
                        onDownloadModel = onDownloadModel,
                        onMicClick = onMicClick,
                        onSpeakResponse = onSpeakResponse,
                        onOpenDrawer = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            scope.launch { drawerState.open() }
                        },
                        onCloseDrawer = { scope.launch { drawerState.close() } }
                    )
                }

                MainRoute.SETTINGS -> {
                    SettingsScreen(
                        state = state,
                        wakeWordEnabled = wakeWordEnabled,
                        initialCategory = settingsInitialCategory,
                        onBack = {
                            settingsInitialCategory = null
                            activeRoute = MainRoute.CHAT
                        },
                        onUpdateSettings = onUpdateSettings,
                        onToggleWakeWord = onToggleWakeWord,
                        onOpenMemory = { showMemorySheet = true },
                        onOpenConnections = { showConnectionsSheet = true },
                        onOpenReleaseNotes = {
                            showReleaseNotesSheet = true
                        },
                        onCheckUpdates = {
                            requestExternalAccessOrRun(
                                context,
                                ExternalAccessRequest(
                                    kind = ExternalAccessKind.UPDATE_CHECK,
                                    urlOrHost = UpdateChecker.LATEST_RELEASE_API,
                                    onConfirm = {
                                        activeRoute = MainRoute.UPDATES
                                        onCheckUpdates()
                                    }
                                )
                            ) { pendingNetworkRequest = it }
                        },
                        onReplayTour = {
                            activeRoute = MainRoute.CHAT
                            introTourStep = 0
                            showIntroTour = true
                        },
                        onOpenUrl = onOpenUrl,
                        onSaveMacro = onSaveMacro,
                        onDeleteMacro = onDeleteMacro,
                        onOpenAbout = {
                            context.startActivity(Intent(context, AboutActivity::class.java))
                        },
                        onCheckPluginUpdates = onCheckPluginUpdates,
                        onOpenAssistantSettings = onOpenAssistantSettings
                    )
                }

                MainRoute.UPDATES -> {
                    UpdateScreen(
                        isChecking = state.isCheckingUpdates,
                        updateStatus = state.updateStatus,
                        onBack = { activeRoute = MainRoute.SETTINGS },
                        onCheckUpdates = onCheckUpdates,
                        onIgnoreVersion = { ver ->
                            onUpdateSettings(state.settings.copy(ignoredUpdateVersion = ver))
                        },
                        onOpenUrl = onOpenUrl
                    )
                }
            }
        }
    }

    if (showModelSheet) {
        ModelStatusSheet(
            state = state,
            onUpdateSettings = onUpdateSettings,
            onRefreshStatus = onRefreshStatus,
            onDownloadModel = onDownloadModel,
            onWarmupModel = onWarmupModel,
            onOpenAssistantSettings = onOpenAssistantSettings,
            onOpenEngineSettings = {
                context.startActivity(
                    Intent(context, com.kairo.agent.SettingsActivity::class.java)
                        .putExtra(com.kairo.agent.SettingsActivity.EXTRA_CATEGORY, SettingsCategory.ENGINE.name)
                )
            },
            onSheetFraction = { liveSheetFraction = it },
            onDismiss = { showModelSheet = false }
        )
    }

    if (showConnectionsSheet) {
        ConnectionsSheet(
            healthConnectGranted = state.healthConnectGranted,
            disabledConnections = state.settings.disabledConnections,
            onToggleConnectionEnabled = { key, enabled ->
                val updated = if (enabled) {
                    state.settings.disabledConnections - key
                } else {
                    state.settings.disabledConnections + key
                }
                onUpdateSettings(state.settings.copy(disabledConnections = updated))
                if (key == "mic" && !enabled && wakeWordEnabled) {
                    onToggleWakeWord(false)
                }
            },
            onMicClick = onMicClick,
            onGrantLocation = onGrantLocation,
            onGrantContacts = onGrantContacts,
            onGrantCall = onGrantCall,
            onOpenNotificationAccess = onOpenNotificationAccess,
            onGrantHealthConnect = onGrantHealthConnect,
            onSheetFraction = { liveSheetFraction = it },
            onDismiss = { showConnectionsSheet = false }
        )
    }

    if (showReleaseNotesSheet) {
        ReleaseNotesSheet(
            state = state,
            onFetchReleaseNotes = {
                requestExternalAccessOrRun(
                    context,
                    ExternalAccessRequest(
                        kind = ExternalAccessKind.ONLINE_RELEASE_NOTES,
                        urlOrHost = UpdateChecker.RELEASES_LIST_API,
                        onConfirm = onFetchReleaseNotes
                    )
                ) { pendingNetworkRequest = it }
            },
            onOpenUrl = onOpenUrl,
            onSheetFraction = { liveSheetFraction = it },
            onDismiss = { showReleaseNotesSheet = false }
        )
    }

    if (showMemorySheet) {
        MemorySheet(
            state = state,
            onAddMemory = onAddMemory,
            onDeleteMemory = onDeleteMemory,
            onClearMemories = onClearMemories,
            onExportMemories = onExportMemories,
            onSheetFraction = { liveSheetFraction = it },
            onDismiss = { showMemorySheet = false }
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun ChatHomeScaffold(
    state: GemmAHomeState,
    draft: String,
    onDraftChange: (String) -> Unit,
    greetingSeed: Int,
    onNextGreetingSeed: () -> Unit,
    sparkleTaps: Int,
    onSparkleTap: () -> Unit,
    onResetSparkleTaps: () -> Unit,
    showQuickActions: Boolean,
    onToggleQuickActions: () -> Unit,
    onHideQuickActions: () -> Unit,
    agentQuickActions: List<Pair<String, String>>,
    isListening: Boolean,
    rmsDb: Float,
    wakeWordEnabled: Boolean,
    attachedImage: Bitmap?,
    attachedDocument: AttachedDocumentContext?,
    drawerState: androidx.compose.material3.DrawerState,
    drawerScrollState: androidx.compose.foundation.ScrollState,
    drawerBlur: Dp,
    listState: LazyListState,
    stickToBottom: Boolean,
    scrollToBottomNonce: Int,
    anySheetOpen: Boolean,
    onOpenModelSheet: () -> Unit,
    onOpenReleaseNotes: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenManageMacros: () -> Unit,
    onRequestClearAllChats: () -> Unit,
    onRequestDeleteChat: (ChatRecord) -> Unit,
    onExportActiveChat: (ExportFormat) -> Unit,
    onExportSavedChat: (ChatRecord, ExportFormat) -> Unit,
    onPickImage: () -> Unit,
    onPickDocument: () -> Unit,
    onClearImage: () -> Unit,
    onClearDocument: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onStickToBottomChange: (Boolean) -> Unit,
    onThinkHarder: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onSelectPersona: (AgentPersona) -> Unit,
    onUpdateSettings: (AgentSettings) -> Unit,
    onNewChat: () -> Unit,
    onNewIncognitoChat: () -> Unit,
    onRegenerateTurn: (Int) -> Unit,
    onSelectTurnVersion: (Int, Int) -> Unit,
    onSelectChat: (ChatRecord) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onDownloadModel: () -> Unit,
    onMicClick: () -> Unit,
    onSpeakResponse: (String) -> Unit,
    onOpenDrawer: () -> Unit,
    onCloseDrawer: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalKairoPalette.current
    val haptics = LocalHapticFeedback.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val describeImagePrompt = stringResource(R.string.overlay_describe_image_prompt)
    val describeDocPrompt = stringResource(R.string.doc_analyze_default_prompt)
    val easterToast = stringResource(R.string.easter_toast)
    val posture = rememberFoldablePosture()

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            MainDrawerContent(
                state = state,
                wakeWordEnabled = wakeWordEnabled,
                drawerScrollState = drawerScrollState,
                isDrawerOpen = drawerState.isOpen,
                onCloseDrawer = onCloseDrawer,
                onNewChat = onNewChat,
                onNewIncognitoChat = onNewIncognitoChat,
                onOpenReleaseNotes = onOpenReleaseNotes,
                onToggleWakeWord = onToggleWakeWord,
                onRequestClearAllChats = onRequestClearAllChats,
                onSelectChat = onSelectChat,
                onRequestDeleteChat = onRequestDeleteChat,
                onExportActiveChat = onExportActiveChat,
                onExportSavedChat = onExportSavedChat,
                onOpenSettings = onOpenSettings
            )
        }
    ) {
        BackHandler(enabled = state.activeTurns.isNotEmpty() && !anySheetOpen && !drawerState.isOpen) {
            onNewChat()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.bg)
                .blur(drawerBlur)
        ) {
            ReactiveAuroraBackground(
                isGenerating = state.isGenerating,
                isListening = isListening,
                rmsDb = rmsDb
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .imePadding()
            ) {
                val canScrollBack by remember(listState) {
                    derivedStateOf { listState.canScrollBackward }
                }
                val pluginRevision = rememberPluginRevision()
                val pluginAddonTools = remember(context, pluginRevision) {
                    PluginManager.getEnabledAddonTools(context).map { (plugin, spec) ->
                        spec.name to "${plugin.name}: ${spec.description}"
                    }
                }
                val topBarFloating = state.activeTurns.isNotEmpty() && canScrollBack
                val floatingPillColor = palette.surface.copy(alpha = 0.94f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (topBarFloating) {
                            Surface(
                                color = floatingPillColor,
                                shape = CircleShape,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .size(40.dp)
                                    .oneUiSurfaceRim(20.dp)
                            ) {
                                IconButton(onClick = onOpenDrawer) { TwoLineMenuIcon() }
                            }
                        } else {
                            IconButton(onClick = onOpenDrawer) { TwoLineMenuIcon() }
                        }
                        Surface(
                            color = if (topBarFloating) floatingPillColor else Color.Transparent,
                            shape = RoundedCornerShape(50),
                            shadowElevation = if (topBarFloating) 4.dp else 0.dp,
                            modifier = Modifier
                                .then(if (topBarFloating) Modifier.oneUiSurfaceRim(24.dp) else Modifier)
                                .clip(RoundedCornerShape(50))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(color = palette.accent),
                                    onClick = onOpenModelSheet
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val modelSubtitle = when (state.settings.backendMode) {
                                    EngineBackendMode.CLOUD_AI -> "Cloud • ${state.settings.cloudModelName}"
                                    EngineBackendMode.LOCAL_HTTP -> state.settings.localModelName
                                    else -> "Gemma 4"
                                }
                                Text(stringResource(R.string.assistant_title), color = onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                                Text(modelSubtitle, color = onSurfaceVariant, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.model_status_cd), tint = onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (state.settings.backendMode == EngineBackendMode.CLOUD_AI) {
                            Surface(
                                color = Color(0xFF4A1E24),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.clickable {
                                    onUpdateSettings(state.settings.copy(backendMode = EngineBackendMode.AUTO))
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.btn_disable_cloud),
                                    color = Color(0xFFF28B82),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        } else if (state.settings.showNerdStats && state.nerdStats != null && state.nerdStats.tokensPerSec > 0f) {
                            Surface(color = palette.pill, shape = RoundedCornerShape(50)) {
                                Text(
                                    text = "${String.format(LocalConfiguration.current.locales[0], "%.1f", state.nerdStats.tokensPerSec)} tok/s • ${state.nerdStats.ramUsedMb}MB",
                                    color = palette.accent,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (topBarFloating) {
                            Surface(
                                color = floatingPillColor,
                                shape = CircleShape,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .size(40.dp)
                                    .oneUiSurfaceRim(20.dp)
                            ) {
                                IconButton(onClick = {
                                    onNextGreetingSeed()
                                    onResetSparkleTaps()
                                    onNewChat()
                                }) {
                                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.new_chat), tint = onSurface, modifier = Modifier.size(21.dp))
                                }
                            }
                        } else {
                            IconButton(onClick = {
                                onNextGreetingSeed()
                                onResetSparkleTaps()
                                onNewChat()
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.new_chat), tint = onSurface, modifier = Modifier.size(21.dp))
                            }
                        }
                    }
                }

                var lastNonEmptyTurns by remember { mutableStateOf<List<ConversationTurn>>(emptyList()) }
                LaunchedEffect(state.activeTurns) {
                    if (state.activeTurns.isNotEmpty()) {
                        lastNonEmptyTurns = state.activeTurns
                    } else {
                        delay(260)
                        if (state.activeTurns.isEmpty()) {
                            lastNonEmptyTurns = emptyList()
                        }
                    }
                }

                SharedTransitionLayout(
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    val oneUiEase = remember { CubicBezierEasing(0.117f, 0.126f, 0.312f, 1f) }
                    AnimatedContent(
                        targetState = state.activeTurns.isEmpty(),
                        transitionSpec = {
                            fadeIn(tween(380, easing = oneUiEase)) togetherWith fadeOut(tween(240))
                        },
                        label = "sparkle_shared_transition"
                    ) { isEmpty ->
                        if (isEmpty) {
                            var homeEntered by remember(greetingSeed) { mutableStateOf(false) }
                            LaunchedEffect(greetingSeed) {
                                homeEntered = false
                                delay(50L)
                                homeEntered = true
                            }
                            val homeAlpha by animateFloatAsState(
                                targetValue = if (homeEntered) 1f else 0f,
                                animationSpec = tween(560, easing = oneUiEase),
                                label = "home_welcome_alpha"
                            )
                            val homeRise by animateFloatAsState(
                                targetValue = if (homeEntered) 0f else 36f,
                                animationSpec = tween(620, easing = oneUiEase),
                                label = "home_welcome_rise"
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState()),
                                contentAlignment = Alignment.Center
                            ) {
                                if (com.kairo.agent.ui.components.LocalActiveIconEasterEgg.current ==
                                    com.kairo.agent.data.IconEasterEgg.HALLOWEEN_SPOOKY
                                ) {
                                    com.kairo.agent.ui.components.HalloweenHomeOverlay(
                                        modifier = Modifier.matchParentSize()
                                    )
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(18.dp),
                                    modifier = Modifier
                                        .padding(horizontal = 24.dp, vertical = 16.dp)
                                        .graphicsLayer {
                                            alpha = homeAlpha
                                            translationY = homeRise
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .sharedElement(
                                                sharedContentState = rememberSharedContentState(key = "kairo_sparkle"),
                                                animatedVisibilityScope = this@AnimatedContent
                                            )
                                            .clip(CircleShape)
                                            .combinedClickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = ripple(bounded = false, color = palette.accent),
                                                onClick = onSparkleTap,
                                                onLongClick = {
                                                    Toast.makeText(context, easterToast, Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                            .padding(8.dp)
                                    ) {
                                        GemmASparkleIcon(size = 44.dp, isAnimating = state.isGenerating || sparkleTaps >= 5)
                                    }
                                    val uniqueGreetings = listOf(
                                        stringResource(R.string.greeting_1),
                                        stringResource(R.string.greeting_2),
                                        stringResource(R.string.greeting_3),
                                        stringResource(R.string.greeting_4),
                                        stringResource(R.string.greeting_5),
                                        stringResource(R.string.greeting_6)
                                    )
                                    val baseGreeting = uniqueGreetings[greetingSeed % uniqueGreetings.size]
                                    val greeting = when {
                                        sparkleTaps >= 15 -> stringResource(R.string.easter_overclocked)
                                        sparkleTaps >= 10 -> stringResource(R.string.easter_silicon)
                                        sparkleTaps >= 5 -> stringResource(R.string.easter_on_device)
                                        else -> baseGreeting
                                    }
                                    LandingBlurText(
                                        text = greeting,
                                        color = onSurface,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 26.sp, fontWeight = FontWeight.Normal)
                                    )

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf(
                                            stringResource(R.string.example_battery),
                                            stringResource(R.string.example_notifications),
                                            stringResource(R.string.example_alarm),
                                            stringResource(R.string.example_capabilities)
                                        ).forEach { example ->
                                            AssistChip(
                                                onClick = { onSendPrompt(example) },
                                                label = { Text(example, color = onSurface, style = MaterialTheme.typography.labelMedium) },
                                                colors = AssistChipDefaults.assistChipColors(containerColor = palette.pill),
                                                border = null
                                            )
                                        }
                                    }

                                    if (state.availability == ModelAvailability.DOWNLOADABLE && !state.settings.bypassCompatibility) {
                                        FilledTonalButton(onClick = onDownloadModel) {
                                            Icon(Icons.Default.Download, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text(stringResource(R.string.btn_download_gemma4))
                                        }
                                    }
                                }
                            }
                        } else {
                            val turnsToRender = if (state.activeTurns.isNotEmpty()) state.activeTurns else lastNonEmptyTurns
                            val coroutineScope = rememberCoroutineScope()
                            val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
                            val currentStickToBottom by rememberUpdatedState(stickToBottom)
                            val currentDragging by rememberUpdatedState(isUserDragging)
                            val currentTurns by rememberUpdatedState(turnsToRender)
                            val currentScrollNonce by rememberUpdatedState(scrollToBottomNonce)
                            val currentGenerating by rememberUpdatedState(state.isGenerating)
                            val chatNestedScroll = remember {
                                object : NestedScrollConnection {
                                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                        if (source == NestedScrollSource.UserInput && available.y > 0.5f && listState.canScrollForward) {
                                            onStickToBottomChange(false)
                                        }
                                        return Offset.Zero
                                    }
                                }
                            }
                            LaunchedEffect(isUserDragging, listState.isScrollInProgress, listState.canScrollForward) {
                                if (!isUserDragging && !listState.isScrollInProgress && !listState.canScrollForward) {
                                    onStickToBottomChange(true)
                                }
                            }
                            LaunchedEffect(listState) {
                                snapshotFlow {
                                    val info = listState.layoutInfo
                                    val lastVis = info.visibleItemsInfo.lastOrNull()
                                    listOf(
                                        currentScrollNonce,
                                        info.totalItemsCount,
                                        info.viewportSize.height,
                                        if (listState.canScrollForward) 1 else 0,
                                        lastVis?.index ?: -1,
                                        lastVis?.offset ?: 0,
                                        lastVis?.size ?: 0,
                                        currentTurns.size,
                                        currentTurns.lastOrNull()?.id ?: "",
                                        currentTurns.lastOrNull()?.response?.length ?: 0,
                                        if (currentGenerating) 1 else 0
                                    )
                                }.collectLatest {
                                    if (currentStickToBottom && !currentDragging) {
                                        withFrameNanos { }
                                        val total = listState.layoutInfo.totalItemsCount
                                        if (currentStickToBottom && !currentDragging && total > 0 && listState.canScrollForward) {
                                            listState.scrollToItem(total - 1)
                                        }
                                    }
                                }
                            }
                            val showJumpToBottom by remember {
                                derivedStateOf { turnsToRender.isNotEmpty() && listState.canScrollForward }
                            }
                            Box(modifier = Modifier.fillMaxSize()) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize().nestedScroll(chatNestedScroll),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(18.dp)
                                ) {
                                    itemsIndexed(
                                        items = turnsToRender,
                                        key = { _, turn -> turn.id }
                                    ) { idx, turn ->
                                        val sparkleModifier = if (idx == 0) {
                                            Modifier.sharedElement(
                                                sharedContentState = rememberSharedContentState(key = "kairo_sparkle"),
                                                animatedVisibilityScope = this@AnimatedContent
                                            )
                                        } else {
                                            Modifier
                                        }
                                        if (posture.isFlexSplit) {
                                            AiResponseCard(
                                                turn = turn,
                                                sparkleModifier = sparkleModifier,
                                                typingHapticsEnabled = state.settings.typingHapticsEnabled,
                                                onSpeak = { onSpeakResponse(turn.response) },
                                                onRegenerate = { onRegenerateTurn(idx) },
                                                onSelectVersion = { ver -> onSelectTurnVersion(idx, ver) },
                                                onThinkHarder = { onThinkHarder(turn.prompt) }
                                            )
                                        } else {
                                            ConversationTurnItem(
                                                turn = turn,
                                                sparkleModifier = sparkleModifier,
                                                typingHapticsEnabled = state.settings.typingHapticsEnabled,
                                                onSpeak = { onSpeakResponse(turn.response) },
                                                onRegenerate = { onRegenerateTurn(idx) },
                                                onSelectVersion = { ver -> onSelectTurnVersion(idx, ver) },
                                                onThinkHarder = { onThinkHarder(turn.prompt) },
                                                onReusePrompt = { onDraftChange(turn.prompt) }
                                            )
                                        }
                                    }
                                    item(key = "chat_bottom_anchor") {
                                        Spacer(Modifier.height(4.dp))
                                    }
                                }
                                val edgeScrimBlur = if (listState.isScrollInProgress && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) 2.dp else 0.dp
                                if (canScrollBack) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(14.dp)
                                            .align(Alignment.TopCenter)
                                            .blur(edgeScrimBlur)
                                            .background(
                                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                                    listOf(palette.bg.copy(alpha = 0.72f), Color.Transparent)
                                                )
                                            )
                                    )
                                }
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = showJumpToBottom,
                                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.85f),
                                    exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.85f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 16.dp, bottom = 10.dp)
                                ) {
                                    Surface(
                                        color = palette.surface.copy(alpha = 0.94f),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onStickToBottomChange(true)
                                                coroutineScope.launch {
                                                    val total = listState.layoutInfo.totalItemsCount
                                                    if (total > 0) listState.animateScrollToItem(total - 1)
                                                }
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowDown,
                                                contentDescription = stringResource(R.string.jump_to_bottom_cd),
                                                tint = palette.accent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.incognitoMode) {
                    Surface(
                        color = Color(0xFF282235),
                        shape = kairoCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Policy, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                                Text(
                                    text = stringResource(R.string.incognito_banner),
                                    color = palette.accent,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            TextButton(onClick = onNewChat, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                Text(stringResource(R.string.exit_incognito), color = onSurface, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                if (state.isGenerating || state.isThermallyThrottled) {
                    val tempStr = if (state.deviceTempC > 0f) "${String.format(LocalConfiguration.current.locales[0], "%.1f", state.deviceTempC)}°C • " else ""
                    val thermalInfo = "$tempStr${state.thermalLabel}"
                    Surface(
                        color = if (state.isThermallyThrottled) Color(0xFF4A1E24) else palette.pill,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (state.isThermallyThrottled) R.string.thermal_guard_label else R.string.device_temp_label,
                                thermalInfo
                            ),
                            color = if (state.isThermallyThrottled) Color(0xFFF28B82) else onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                if (posture.isFlexSplit) {
                    Spacer(Modifier.height(posture.hingeThicknessDp))
                }

                val bottomAreaModifier = if (posture.isFlexSplit) {
                    Modifier
                        .height(posture.bottomPaneHeightDp)
                        .fillMaxWidth()
                } else {
                    Modifier.fillMaxWidth()
                }

                Column(modifier = bottomAreaModifier) {
                    if (posture.isFlexSplit) {
                        val turnsForFlex = if (state.activeTurns.isNotEmpty()) state.activeTurns else lastNonEmptyTurns
                        if (turnsForFlex.isNotEmpty()) {
                            val flexUserListState = rememberLazyListState()
                            LaunchedEffect(turnsForFlex.size) {
                                if (turnsForFlex.isNotEmpty()) {
                                    flexUserListState.scrollToItem(turnsForFlex.size - 1)
                                }
                            }
                            Surface(
                                color = palette.pill.copy(alpha = 0.5f),
                                shape = kairoCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                LazyColumn(
                                    state = flexUserListState,
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(turnsForFlex) { turn ->
                                        UserPromptBubble(
                                            turn = turn,
                                            onReusePrompt = { onDraftChange(turn.prompt) }
                                        )
                                    }
                                }
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }

                val slashOrAtQuery = remember(draft) {
                    val m = Regex("""(?:^|\s)([/@])([a-z0-9_]*)$""").find(draft)
                    m?.let { it.groupValues[1] to it.groupValues[2] }
                }
                if (slashOrAtQuery != null) {
                    val (sigil, prefix) = slashOrAtQuery
                    val matchedMacros = if (sigil == "/") {
                        state.customMacros.filter {
                            it.trigger.contains(prefix, ignoreCase = true) ||
                                it.title.contains(prefix, ignoreCase = true)
                        }
                    } else emptyList()
                    val allTools = (pluginAddonTools + listOf(
                        "get_weather" to stringResource(R.string.tool_hint_weather),
                        "get_current_time" to stringResource(R.string.tool_hint_time),
                        "run_python_script" to stringResource(R.string.tool_hint_python),
                        "find_local_image" to stringResource(R.string.tool_hint_image),
                        "search_ephemeral_memory" to stringResource(R.string.tool_hint_memory),
                        "web_search" to stringResource(R.string.tool_hint_web),
                        "get_health_summary" to stringResource(R.string.tool_hint_health),
                        "call_person" to stringResource(R.string.tool_hint_call),
                        "send_whatsapp" to stringResource(R.string.tool_hint_whatsapp),
                        "get_device_status" to stringResource(R.string.tool_hint_device),
                        "get_notifications" to stringResource(R.string.tool_hint_notifications),
                        "set_alarm" to stringResource(R.string.tool_hint_alarm),
                        "set_timer" to stringResource(R.string.tool_hint_timer),
                        "toggle_flashlight" to stringResource(R.string.tool_hint_flashlight),
                        "translate_text" to stringResource(R.string.tool_hint_translate),
                        "calculate_or_convert" to stringResource(R.string.tool_hint_calculate),
                        "open_app" to stringResource(R.string.tool_hint_open_app),
                        "open_split_screen" to stringResource(R.string.tool_hint_split_screen)
                    )).filter { it.first.contains(prefix, ignoreCase = true) }
                    if (matchedMacros.isNotEmpty() || allTools.isNotEmpty() || sigil == "/") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            matchedMacros.forEach { macro ->
                                AssistChip(
                                    onClick = {
                                        onDraftChange(macro.promptTemplate)
                                    },
                                    label = { Text("/${macro.trigger} ★ ${macro.title}", color = onSurface, style = MaterialTheme.typography.labelSmall) },
                                    colors = AssistChipDefaults.assistChipColors(containerColor = palette.accent.copy(alpha = 0.22f)),
                                    border = null
                                )
                            }
                            if (sigil == "/") {
                                AssistChip(
                                    onClick = onOpenManageMacros,
                                    label = { Text(stringResource(R.string.macros_manage_chip), color = onSurfaceVariant, style = MaterialTheme.typography.labelSmall) },
                                    colors = AssistChipDefaults.assistChipColors(containerColor = palette.surface),
                                    border = null
                                )
                            }
                            allTools.forEach { (toolName, desc) ->
                                AssistChip(
                                    onClick = {
                                        onDraftChange(draft.replace(Regex("""([/@])[a-z0-9_]*$"""), "$sigil$toolName "))
                                    },
                                    label = { Text("$sigil$toolName • $desc", color = palette.accent, style = MaterialTheme.typography.labelSmall) },
                                    colors = AssistChipDefaults.assistChipColors(containerColor = palette.pill),
                                    border = null
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showQuickActions,
                    enter = expandVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(220)),
                    exit = shrinkVertically() + fadeOut(tween(160))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AgentPersona.entries.forEach { persona ->
                                FilterChip(
                                    selected = state.selectedPersona == persona,
                                    onClick = { onSelectPersona(persona) },
                                    label = { Text(stringResource(persona.labelRes()), style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = palette.pill,
                                        selectedContainerColor = palette.accent.copy(alpha = 0.22f),
                                        labelColor = onSurfaceVariant,
                                        selectedLabelColor = palette.accent
                                    ),
                                    border = null
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            agentQuickActions.forEach { (label, promptText) ->
                                AssistChip(
                                    onClick = {
                                        onHideQuickActions()
                                        if (promptText.endsWith(" ")) onDraftChange(promptText)
                                        else onSendPrompt(promptText)
                                    },
                                    label = { Text(label, color = onSurface) },
                                    colors = AssistChipDefaults.assistChipColors(containerColor = palette.pill),
                                    border = null
                                )
                            }
                        }
                    }
                }

                if (attachedImage != null || attachedDocument != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (attachedImage != null) {
                            Surface(color = palette.pill, shape = kairoCornerShape(14.dp)) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val attachedImageBitmap = remember(attachedImage) { attachedImage.asImageBitmap() }
                                    Image(
                                        bitmap = attachedImageBitmap,
                                        contentDescription = stringResource(R.string.selected_image_cd),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                    Text(stringResource(R.string.image_attached), color = onSurface, style = MaterialTheme.typography.labelMedium)
                                    IconButton(onClick = onClearImage, modifier = Modifier.size(24.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.remove_image_cd), tint = onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                        if (attachedDocument != null) {
                            Surface(color = palette.pill, shape = kairoCornerShape(14.dp)) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Description, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                                    Text(
                                        text = stringResource(R.string.doc_attached_fmt, attachedDocument.fileName, attachedDocument.pageCount),
                                        color = onSurface,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    IconButton(onClick = onClearDocument, modifier = Modifier.size(24.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.remove_doc_cd), tint = onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                val submitDraft = {
                    val trimmed = draft.trim()
                    if (trimmed.isNotEmpty() || attachedImage != null || attachedDocument != null) {
                        val fallbackPrompt = when {
                            attachedDocument != null -> describeDocPrompt
                            else -> describeImagePrompt
                        }
                        onSendPrompt(trimmed.ifEmpty { fallbackPrompt })
                        onDraftChange("")
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (posture.isCompactCoverScreen) 8.dp else 14.dp,
                            vertical = if (posture.isFlexSplit) 14.dp else 10.dp
                        )
                        .animatedAiBorder(isActive = state.isGenerating, cornerRadius = 28.dp),
                    shape = RoundedCornerShape(28.dp),
                    color = palette.pill
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(
                            start = if (posture.isCompactCoverScreen) 4.dp else 6.dp,
                            end = 8.dp,
                            top = 6.dp,
                            bottom = 6.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!posture.isCompactCoverScreen) {
                            IconButton(onClick = onToggleQuickActions) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = stringResource(R.string.modes_suggestions_cd),
                                    tint = if (showQuickActions || state.selectedPersona != AgentPersona.DEFAULT) palette.accent else onSurface
                                )
                            }
                        }
                        var showAttachMenu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { showAttachMenu = true }) {
                                Icon(Icons.Default.AddCircleOutline, contentDescription = stringResource(R.string.attach_media_cd), tint = palette.accent)
                            }
                            DropdownMenu(
                                expanded = showAttachMenu,
                                onDismissRequest = { showAttachMenu = false },
                                containerColor = palette.surface
                            ) {
                                if (posture.isCompactCoverScreen) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.modes_suggestions_cd), color = onSurface) },
                                        leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showAttachMenu = false
                                            onToggleQuickActions()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.attach_image_menu), color = onSurface) },
                                    leadingIcon = { Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        showAttachMenu = false
                                        onPickImage()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.attach_document_menu), color = onSurface) },
                                    leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        showAttachMenu = false
                                        onPickDocument()
                                    }
                                )
                            }
                        }
                        BasicTextField(
                            value = draft,
                            onValueChange = onDraftChange,
                            textStyle = if (LocalSesl9Enabled.current) MaterialTheme.typography.bodyLarge.copy(color = onSurface) else TextStyle(color = onSurface, fontSize = 16.sp),
                            cursorBrush = SolidColor(palette.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitDraft() }),
                            maxLines = 4,
                            modifier = Modifier
                                .weight(1f)
                                .onPreviewKeyEvent { keyEvent ->
                                    if (keyEvent.type == KeyEventType.KeyDown &&
                                        (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) &&
                                        !keyEvent.isShiftPressed
                                    ) {
                                        submitDraft()
                                        true
                                    } else {
                                        false
                                    }
                                },
                            decorationBox = { innerTextField ->
                                if (draft.isEmpty()) {
                                    if (isListening) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ListeningWaveformIndicator()
                                            Text(stringResource(R.string.listening), color = palette.accent, fontSize = 16.sp)
                                        }
                                    } else {
                                        Text(stringResource(R.string.ask_kairo), color = onSurfaceVariant, fontSize = 16.sp)
                                    }
                                }
                                innerTextField()
                            }
                        )
                        IconButton(onClick = onMicClick) {
                            Icon(
                                imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = stringResource(R.string.overlay_voice_input_cd),
                                tint = if (isListening) Color(0xFFF28B82) else onSurface
                            )
                        }
                        val canSend = draft.isNotBlank() || attachedImage != null || attachedDocument != null
                        val stopRed = Color(0xFFF28B82)
                        val sendScale by animateFloatAsState(
                            targetValue = if (state.isGenerating || canSend) 1.06f else 0.96f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "send_scale"
                        )
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .scale(sendScale)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        state.isGenerating -> stopRed
                                        canSend -> palette.accent
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(color = Color.White),
                                    enabled = state.isGenerating || canSend,
                                    onClick = {
                                        if (state.isGenerating) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onStopGeneration()
                                        } else {
                                            submitDraft()
                                        }
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isGenerating) Icons.Default.Stop else Icons.Default.ArrowUpward,
                                contentDescription = stringResource(if (state.isGenerating) R.string.stop_generating_cd else R.string.overlay_send_cd),
                                tint = if (state.isGenerating || canSend) palette.bg else onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun TwoLineMenuIcon() {
    val onSurface = MaterialTheme.colorScheme.onSurface
    if (LocalSesl9Enabled.current) {
        androidx.compose.material3.Icon(
            painterResource(OneUiR.drawable.ic_oui_drawer),
            contentDescription = stringResource(R.string.open_navigation_cd),
            tint = onSurface
        )
        return
    }
    val menuDesc = stringResource(R.string.open_navigation_cd)
    Column(
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.padding(4.dp).semantics { contentDescription = menuDesc }
    ) {
        Box(modifier = Modifier.width(18.dp).height(2.dp).background(onSurface, RoundedCornerShape(1.dp)))
        Box(modifier = Modifier.width(18.dp).height(2.dp).background(onSurface, RoundedCornerShape(1.dp)))
    }
}

internal fun openDefaultAssistantSettings(context: Context) {
    val voiceIntent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
    val fallbackIntent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
    runCatching {
        context.startActivity(if (voiceIntent.resolveActivity(context.packageManager) != null) voiceIntent else fallbackIntent)
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun MainScreenPreview() {
    GemmATheme(darkTheme = true) {
        MainScreenContent(
            state = GemmAHomeState(availability = ModelAvailability.AVAILABLE),
            isListening = false,
            partialTranscript = "",
            wakeWordEnabled = false,
            onSendPrompt = {},
            onNewChat = {},
            onSelectChat = {},
            onClearChats = {},
            onAddMemory = {},
            onDeleteMemory = {},
            onClearMemories = {},
            onToggleWakeWord = {},
            onRefreshStatus = {},
            onDownloadModel = {},
            onWarmupModel = {},
            onMicClick = {},
            onOpenAssistantSettings = {}
        )
    }
}
