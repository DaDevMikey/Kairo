package com.kairo.agent.ui.main

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import com.kairo.agent.ui.components.kairoCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import com.kairo.agent.ui.components.KairoButton as Button
import com.kairo.agent.ui.components.KairoCircularProgressIndicator as CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import com.kairo.agent.ui.components.KairoFilledTonalButton as FilledTonalButton
import com.kairo.agent.ui.components.KairoFilterChip as FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import com.kairo.agent.ui.components.KairoIcon as Icon
import androidx.compose.material3.IconButton
import com.kairo.agent.ui.components.KairoLinearProgressIndicator as LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import com.kairo.agent.ui.components.KairoOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.kairo.agent.ui.components.KairoSurface as Surface
import com.kairo.agent.ui.components.KairoSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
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
import com.kairo.agent.R
import com.kairo.agent.agent.AgentPersona
import com.kairo.agent.agent.AndroidAgentTools
import com.kairo.agent.agent.ScreenContextHolder
import com.kairo.agent.data.AgentSettings
import com.kairo.agent.data.AgentSettingsStore
import com.kairo.agent.data.AiCoreModelProfile
import com.kairo.agent.data.ChatHistoryStore
import com.kairo.agent.data.ChatRecord
import com.kairo.agent.data.EngineBackendMode
import com.kairo.agent.data.MemoryStore
import com.kairo.agent.engine.CompatibilityChecker
import com.kairo.agent.engine.ModelAvailability
import com.kairo.agent.service.WakeWordService
import com.kairo.agent.ui.components.animatedAiBorder
import com.kairo.agent.ui.components.BlurIntoText
import com.kairo.agent.ui.components.GemmASparkleIcon
import com.kairo.agent.ui.components.ResponseShineSweep
import com.kairo.agent.ui.components.StarDustParticles
import com.kairo.agent.ui.components.ListeningWaveformIndicator
import com.kairo.agent.ui.components.ReactiveAuroraBackground
import com.kairo.agent.ui.components.RichResponseText
import com.kairo.agent.ui.components.ThinkingDotsIndicator
import com.kairo.agent.ui.onboarding.OnboardingScreen
import com.kairo.agent.ui.theme.GemmATheme
import com.kairo.agent.update.UpdateCheckResult
import com.kairo.agent.update.UpdateChecker
import com.kairo.agent.voice.VoiceController
import kotlinx.coroutines.launch

private val GeminiBgTop = Color(0xFF000000)
private val GeminiBgGlow = Color(0xFF0B193C)
private val GeminiDrawerBg = Color(0xFF0E0F11)
private val GeminiPillBg = Color(0xFF1E1F20)
private val GeminiChipBg = Color(0xFF282A2C)
private val GeminiTextPrimary = Color(0xFFE3E3E3)
private val GeminiTextSecondary = Color(0xFF8E918F)
private val GeminiAccentBlue = Color(0xFFA8C7FA)
private val GeminiListeningRed = Color(0xFFF28B82)
private val ActionSuccessGreen = Color(0xFF81C995)
private val ActionErrorRed = Color(0xFFF28B82)

// Quick actions are built dynamically with stringResource in the composable
// (see MainScreenContent where AgentQuickActions is replaced by agentQuickActions val)

@Composable
fun MainScreen(
    onItemClick: (NavKey) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val viewModel: MainScreenViewModel = viewModel {
        val memoryStore = MemoryStore(context)
        MainScreenViewModel(
            chatHistoryStore = ChatHistoryStore(context),
            memoryStore = memoryStore,
            agentTools = AndroidAgentTools(context, memoryStore),
            settingsStore = AgentSettingsStore(context),
            compatibilityChecker = CompatibilityChecker(context),
            updateChecker = UpdateChecker(context)
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val wakeWordRunning by WakeWordService.isRunning.collectAsStateWithLifecycle()

    val voiceController = remember(context) {
        VoiceController(context) { spoken ->
            viewModel.sendPrompt(spoken)
        }
    }
    val voiceState by voiceController.state.collectAsStateWithLifecycle()

    LaunchedEffect(voiceState.voiceError) {
        voiceState.voiceError?.let { msg ->
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    val speechIntentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
            .orEmpty()
        if (spoken.isNotEmpty()) {
            viewModel.sendPrompt(spoken)
        }
    }

    DisposableEffect(voiceController) {
        onDispose { voiceController.release() }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) voiceController.toggleListening()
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

    LifecycleResumeEffect(Unit) {
        viewModel.consumeOverlayHandoff()
        onPauseOrDispose {}
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            attachedImage = ScreenContextHolder.decodeBitmapFromUri(context, uri)
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshChats()
        viewModel.refreshMemories()
        viewModel.runCompatibilityChecks()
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
                onGrantMic = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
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
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata")))
                    }
                },
                onOpenNotificationAccess = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                onOpenAssistantSettings = { openDefaultAssistantSettings(context) },
                onComplete = { name ->
                    context.getSharedPreferences("kairo_ui_prefs", Context.MODE_PRIVATE)
                        .edit().putBoolean("pending_intro_tour", true).apply()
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
                onPickImage = {
                    imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onClearImage = { attachedImage = null },
                onSendPrompt = { prompt ->
                    val img = attachedImage
                    attachedImage = null
                    viewModel.sendPrompt(prompt, img)
                },
                onThinkHarder = { prompt ->
                    viewModel.sendPrompt(prompt, thinkHarder = true)
                },
                onSelectPersona = viewModel::selectPersona,
                onUpdateSettings = viewModel::updateSettings,
                onToggleIncognito = viewModel::toggleIncognitoMode,
                onRunCompatibilityChecks = viewModel::runCompatibilityChecks,
                onNewChat = { viewModel.startNewChat(incognito = false) },
                onNewIncognitoChat = { viewModel.startNewChat(incognito = true) },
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
                onFetchReleaseNotes = viewModel::fetchReleaseNotes,
                onOpenUrl = { url -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) },
                onMicClick = {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        if (wakeWordRunning) WakeWordService.stop(context)
                        if (android.speech.SpeechRecognizer.isRecognitionAvailable(context)) {
                            voiceController.toggleListening()
                        } else {
                            val speechIntent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            }
                            runCatching { speechIntentLauncher.launch(speechIntent) }
                                .onFailure {
                                    android.widget.Toast.makeText(context, "Speech recognition unavailable", android.widget.Toast.LENGTH_SHORT).show()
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
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata")))
                    }
                },
                onOpenNotificationAccess = {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                },
                onOpenAssistantSettings = { openDefaultAssistantSettings(context) },
                modifier = modifier
            )
        }
    }
}

// UniqueGreetings are defined inline with stringResource in the composable

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun MainScreenContent(
    state: GemmAHomeState,
    isListening: Boolean,
    rmsDb: Float = 0f,
    partialTranscript: String,
    wakeWordEnabled: Boolean,
    attachedImage: Bitmap? = null,
    onPickImage: () -> Unit = {},
    onClearImage: () -> Unit = {},
    onSendPrompt: (String) -> Unit,
    onThinkHarder: (String) -> Unit = {},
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
    modifier: Modifier = Modifier
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showModelSheet by remember { mutableStateOf(false) }
    var showMemorySheet by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var showConnectionsSheet by remember { mutableStateOf(false) }
    var showReleaseNotesSheet by remember { mutableStateOf(false) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var showUpdateScreen by remember { mutableStateOf(false) }
    var liveSheetFraction by remember { mutableStateOf(0f) }
    var sparkleTaps by remember { mutableStateOf(0) }
    var pendingDeleteChat by remember { mutableStateOf<ChatRecord?>(null) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    val context = LocalContext.current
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
    var draft by remember { mutableStateOf("") }
    var showIntroTour by remember {
        mutableStateOf(
            context.getSharedPreferences("kairo_ui_prefs", Context.MODE_PRIVATE)
                .getBoolean("pending_intro_tour", false)
        )
    }
    var introTourStep by remember { mutableStateOf(0) }
    val pkgInfo = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
    }
    val currentVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pkgInfo?.longVersionCode?.toInt() ?: 1
    } else {
        @Suppress("DEPRECATION")
        pkgInfo?.versionCode ?: 1
    }
    val currentVersionName = pkgInfo?.versionName ?: "1.2.0"
    var showWhatsNewDialog by remember {
        val prefs = context.getSharedPreferences("kairo_ui_prefs", Context.MODE_PRIVATE)
        val lastCode = prefs.getInt("last_seen_version_code", -1)
        val updated = lastCode != currentVersionCode && state.settings.hasCompletedOnboarding
        mutableStateOf(updated)
    }

    if (showWhatsNewDialog) {
        val matchingRemoteNotes = state.releaseNotes
            .firstOrNull { it.tagName.equals("v$currentVersionName", ignoreCase = true) }
            ?.body
            ?.takeIf { it.isNotBlank() }
        val latestNotes = matchingRemoteNotes
            ?: "## v$currentVersionName\n- Smooth character-by-character blur reveal across multi-line & soft-wrapped chat responses\n- One UI 9.5 Design refresh matching Twidget tokens with Kairo Galaxy sparkle icon\n- Foolproof setup wizard with optional update-check toggle, clearer labels, and hints\n- Fixed GitHub updater APK asset selection when plugin APKs are attached"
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
        val tourSteps = listOf(
            Triple(
                "Welcome to Kairo",
                "Kairo runs 100% on-device with Gemma 4. Type any question, or tap the star button for modes & quick prompts.",
                "Try: \"What's my battery and storage status?\""
            ),
            Triple(
                "Guarantee Tools with / or @",
                "Prefix any tool with / or @ (like @weather, /python, or @find_local_image) to force Kairo to execute that exact tool.",
                "Try: \"@weather current\""
            ),
            Triple(
                "Chess Coach & Screen Context",
                "Open Kairo's floating overlay over Chess.com or any app, switch to Chess Coach mode, and ask for next-move ideas or threats.",
                "Try: \"Analyze this position and suggest the best move\""
            ),
            Triple(
                "Privacy & Thermal Guard",
                "Use Incognito Context in Settings for zero-history sessions. Kairo also monitors live device temperature while generating.",
                "Ready? Try it yourself now!"
            )
        )
        val (title, desc, example) = tourSteps[introTourStep]
        val isLast = introTourStep == tourSteps.lastIndex
        val dismissTour = {
            context.getSharedPreferences("kairo_ui_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("pending_intro_tour", false).apply()
            showIntroTour = false
            introTourStep = 0
        }
        com.kairo.agent.ui.components.KairoAlertDialog(
            onDismissRequest = dismissTour,
            containerColor = com.kairo.agent.ui.components.pluginSurfaceColor(GeminiDrawerBg),
            titleContentColor = GeminiTextPrimary,
            textContentColor = GeminiTextSecondary,
            icon = { GemmASparkleIcon(size = 36.dp, isAnimating = true) },
            title = { Text("$title (${introTourStep + 1}/${tourSteps.size})", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(desc, style = MaterialTheme.typography.bodyMedium, color = GeminiTextPrimary)
                    Surface(
                        color = GeminiPillBg,
                        shape = kairoCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().clickable {
                            val clean = example.removePrefix("Try: \"").removeSuffix("\"")
                            if (!isLast) {
                                draft = clean
                                dismissTour()
                            }
                        }
                    ) {
                        Text(
                            text = example,
                            color = GeminiAccentBlue,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (isLast) dismissTour() else introTourStep += 1
                }) {
                    Text(if (isLast) "Ready? Try it yourself now!" else "Next")
                }
            },
            dismissButton = {
                TextButton(onClick = dismissTour) { Text("Skip", color = GeminiTextSecondary) }
            }
        )
    }

    if (showClearAllConfirm) {
        com.kairo.agent.ui.components.KairoAlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            containerColor = com.kairo.agent.ui.components.pluginSurfaceColor(GeminiDrawerBg),
            titleContentColor = GeminiTextPrimary,
            textContentColor = GeminiTextSecondary,
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Color(0xFFF28B82)) },
            title = { Text(stringResource(R.string.clear_all_chats_title), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.clear_all_chats_body, state.recentChats.size)) },
            confirmButton = {
                Button(onClick = {
                    onClearChats()
                    showClearAllConfirm = false
                }) { Text(stringResource(R.string.clear_all)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirm = false }) { Text(stringResource(R.string.cancel), color = GeminiTextSecondary) }
            }
        )
    }

    pendingDeleteChat?.let { chatToDelete ->
        com.kairo.agent.ui.components.KairoAlertDialog(
            onDismissRequest = { pendingDeleteChat = null },
            containerColor = com.kairo.agent.ui.components.pluginSurfaceColor(GeminiDrawerBg),
            titleContentColor = GeminiTextPrimary,
            textContentColor = GeminiTextSecondary,
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Color(0xFFF28B82)) },
            title = { Text(stringResource(R.string.delete_chat_title), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.delete_chat_body, chatToDelete.prompt.take(60))) },
            confirmButton = {
                Button(onClick = {
                    onDeleteChat(chatToDelete.id)
                    pendingDeleteChat = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteChat = null }) { Text(stringResource(R.string.cancel), color = GeminiTextSecondary) }
            }
        )
    }

    state.pendingToolConfirmation?.let { pending ->
        com.kairo.agent.ui.components.KairoAlertDialog(
            onDismissRequest = { pending.onDecision(false) },
            containerColor = com.kairo.agent.ui.components.pluginSurfaceColor(GeminiDrawerBg),
            titleContentColor = GeminiTextPrimary,
            textContentColor = GeminiTextSecondary,
            title = { Text(stringResource(R.string.confirm_action_colon, pending.toolName), fontWeight = FontWeight.SemiBold) },
            text = {
                Text(stringResource(R.string.confirm_action_body, pending.toolName, pending.detail))
            },
            confirmButton = {
                Button(onClick = { pending.onDecision(true) }) { Text(stringResource(R.string.allow)) }
            },
            dismissButton = {
                TextButton(onClick = { pending.onDecision(false) }) { Text(stringResource(R.string.cancel), color = GeminiTextSecondary) }
            }
        )
    }
    var showIdleEasterEgg by remember { mutableStateOf(false) }
    var greetingSeed by remember { mutableStateOf(0) }
    var showQuickActions by remember { mutableStateOf(false) }
    var showDrawerSearch by remember { mutableStateOf(false) }
    var drawerSearchQuery by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val drawerScrollState = rememberScrollState()
    val localContext = LocalContext.current
    val palette = com.kairo.agent.ui.theme.LocalKairoPalette.current

    LaunchedEffect(drawerState.isOpen) {
        if (drawerState.isOpen) {
            drawerScrollState.scrollTo(0)
        }
    }

    LaunchedEffect(partialTranscript) { if (partialTranscript.isNotEmpty()) draft = partialTranscript }
    LaunchedEffect(state.activeTurns.size, state.activeTurns.lastOrNull()?.response?.length) {
        if (state.activeTurns.isNotEmpty()) listState.animateScrollToItem(state.activeTurns.lastIndex)
    }
    LaunchedEffect(state.activeTurns.size, draft, isListening) {
        showIdleEasterEgg = false
        kotlinx.coroutines.delay(45_000L)
        showIdleEasterEgg = true
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerShape = if (com.kairo.agent.ui.theme.LocalSesl9Enabled.current)
                    RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp) else androidx.compose.material3.DrawerDefaults.shape,
                drawerContainerColor = palette.surface,
                drawerContentColor = GeminiTextPrimary
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(drawerScrollState)
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Kairo",
                            style = if (com.kairo.agent.ui.theme.LocalSesl9Enabled.current) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Medium,
                            color = GeminiTextPrimary,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                        Row {
                            IconButton(onClick = {
                                showDrawerSearch = !showDrawerSearch
                                if (!showDrawerSearch) drawerSearchQuery = ""
                            }) {
                                Icon(Icons.Default.Search, contentDescription = stringResource(R.string.drawer_search_placeholder), tint = GeminiTextPrimary)
                            }
                            IconButton(onClick = { scope.launch { drawerState.close() } }) {
                                Icon(Icons.Default.Close, contentDescription = "Close drawer", tint = GeminiTextPrimary)
                            }
                        }
                    }

                AnimatedVisibility(visible = showDrawerSearch) {
                        if (com.kairo.agent.ui.theme.LocalSesl9Enabled.current) {
                            com.kairo.agent.ui.components.OneUiSearchField(
                                value = drawerSearchQuery, onValueChange = { drawerSearchQuery = it },
                                hint = "Search recent chats", modifier = Modifier.padding(bottom = 10.dp)
                            )
                        } else {
                        OutlinedTextField(
                            value = drawerSearchQuery,
                            onValueChange = { drawerSearchQuery = it },
                            placeholder = { Text(stringResource(R.string.drawer_search_placeholder), color = GeminiTextSecondary) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            shape = kairoCornerShape(16.dp)
                        )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(color = GeminiAccentBlue)
                                ) {
                                    onNewChat()
                                    scope.launch { drawerState.close() }
                                },
                            shape = RoundedCornerShape(50),
                            color = GeminiPillBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, tint = GeminiTextPrimary, modifier = Modifier.size(18.dp))
                                Text(stringResource(R.string.new_chat), color = GeminiTextPrimary, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(color = GeminiAccentBlue)
                                ) {
                                    onNewIncognitoChat()
                                    scope.launch { drawerState.close() }
                                },
                            shape = RoundedCornerShape(50),
                            color = Color(0xFF282235)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Policy, contentDescription = "Incognito chat", tint = GeminiAccentBlue, modifier = Modifier.size(18.dp))
                                Text(stringResource(R.string.incognito_chat), color = GeminiAccentBlue, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    DrawerMenuRow(Icons.Default.NewReleases, stringResource(R.string.drawer_release_notes)) {
                        scope.launch { drawerState.close() }
                        onFetchReleaseNotes()
                        showReleaseNotesSheet = true
                    }
                    DrawerMenuRow(Icons.Default.Policy, stringResource(R.string.drawer_privacy_credits)) {
                        scope.launch { drawerState.close() }
                        showPrivacySheet = true
                    }
                    DrawerMenuRow(Icons.Default.AutoAwesome, stringResource(R.string.drawer_about_kairo)) {
                        scope.launch { drawerState.close() }
                        context.startActivity(Intent(context, com.kairo.agent.AboutActivity::class.java))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(kairoCornerShape(12.dp))
                            .clickable { onToggleWakeWord(!wakeWordEnabled) }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Icon(
                                imageVector = Icons.Default.Hearing,
                                contentDescription = null,
                                tint = if (wakeWordEnabled) GeminiAccentBlue else GeminiTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(stringResource(R.string.drawer_wake_word), color = GeminiTextPrimary, style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(checked = wakeWordEnabled, onCheckedChange = onToggleWakeWord)
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color(0xFF232528))

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.recent_chats), style = MaterialTheme.typography.labelLarge, color = GeminiTextSecondary)
                        if (state.recentChats.isNotEmpty()) {
                            TextButton(onClick = { showClearAllConfirm = true }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = GeminiTextSecondary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.clear), color = GeminiTextSecondary)
                            }
                        }
                    }

                    val filteredChats = remember(state.recentChats, drawerSearchQuery) {
                        if (drawerSearchQuery.isBlank()) state.recentChats
                        else state.recentChats.filter {
                            it.prompt.contains(drawerSearchQuery, ignoreCase = true) ||
                                it.response.contains(drawerSearchQuery, ignoreCase = true)
                        }
                    }

                    if (filteredChats.isEmpty()) {
                        Text(
                            text = if (state.recentChats.isEmpty()) stringResource(R.string.drawer_no_chats_yet) else stringResource(R.string.drawer_no_matching_chats),
                            style = MaterialTheme.typography.bodySmall,
                            color = GeminiTextSecondary,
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
                                            indication = ripple(color = GeminiAccentBlue)
                                        ) {
                                            onSelectChat(chat)
                                            scope.launch { drawerState.close() }
                                        }
                                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(chat.prompt, color = GeminiTextPrimary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (chat.timestampMs > 0L) {
                                            Text(
                                                text = DateUtils.getRelativeTimeSpanString(chat.timestampMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                                                color = GeminiTextSecondary,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                    IconButton(onClick = { pendingDeleteChat = chat }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete chat", tint = GeminiTextSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                    } // end scrollable drawer content

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color(0xFF232528))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(stringResource(R.string.drawer_kairo_by), color = GeminiTextPrimary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.drawer_on_device), color = GeminiAccentBlue, style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = {
                            scope.launch { drawerState.close() }
                            showSettingsScreen = true
                        }) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = GeminiTextPrimary)
                        }
                    }
                }
            }
        }
    ) {
        val density = LocalDensity.current
        val drawerWidthPx = with(density) { 360.dp.toPx() }
        val drawerOffset = drawerState.currentOffset
        val drawerProgress = if (drawerOffset.isNaN()) {
            if (drawerState.isOpen) 1f else 0f
        } else {
            (1f + (drawerOffset / drawerWidthPx)).coerceIn(0f, 1f)
        }
        val anySheetOpen = showModelSheet || showMemorySheet || showPrivacySheet || showConnectionsSheet || showReleaseNotesSheet
        BackHandler(enabled = state.activeTurns.isNotEmpty() && !anySheetOpen && !drawerState.isOpen) {
            onNewChat()
        }
        LaunchedEffect(anySheetOpen) {
            if (!anySheetOpen) liveSheetFraction = 0f
        }
        val fallbackSheetBlur by animateFloatAsState(
            targetValue = if (anySheetOpen) 12f else 0f,
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
            label = "sheet_blur"
        )
        val effectiveSheetBlur = if (anySheetOpen && liveSheetFraction > 0f) liveSheetFraction * 12f else fallbackSheetBlur
        val liveBlur = maxOf(effectiveSheetBlur, drawerProgress * 14f).dp

        Box(
            modifier = modifier
                .fillMaxSize()
                .background(palette.bg)
                .blur(liveBlur)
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
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) { TwoLineMenuIcon() }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(color = GeminiAccentBlue)
                                ) { showModelSheet = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val modelSubtitle = when (state.settings.backendMode) {
                                com.kairo.agent.data.EngineBackendMode.CLOUD_AI -> "Cloud • ${state.settings.cloudModelName}"
                                com.kairo.agent.data.EngineBackendMode.LOCAL_HTTP -> state.settings.localModelName
                                else -> "Gemma 4"
                            }
                            Text("Kairo", color = GeminiTextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                            Text(modelSubtitle, color = GeminiTextSecondary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Model status", tint = GeminiTextSecondary, modifier = Modifier.size(18.dp))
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
                            Surface(color = GeminiChipBg, shape = RoundedCornerShape(50)) {
                                Text(
                                    text = "${"%.1f".format(state.nerdStats.tokensPerSec)} tok/s • ${state.nerdStats.ramUsedMb}MB",
                                    color = GeminiAccentBlue,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        IconButton(onClick = {
                            greetingSeed++
                            sparkleTaps = 0
                            onNewChat()
                        }) {
                            Icon(Icons.Default.Edit, contentDescription = "New chat", tint = GeminiTextPrimary, modifier = Modifier.size(21.dp))
                        }
                    }
                }

                var lastNonEmptyTurns by remember { mutableStateOf<List<ConversationTurn>>(emptyList()) }
                LaunchedEffect(state.activeTurns) {
                    if (state.activeTurns.isNotEmpty()) {
                        lastNonEmptyTurns = state.activeTurns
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
                                kotlinx.coroutines.delay(50L)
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
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(18.dp),
                                    modifier = Modifier
                                        .padding(horizontal = 24.dp)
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
                                                indication = ripple(bounded = false, color = GeminiAccentBlue),
                                                onClick = { sparkleTaps++ },
                                                onLongClick = {
                                                    android.widget.Toast.makeText(
                                                        localContext,
                                                        "✦ Kairo Engine • On-Device • Built by DaManMikey",
                                                        android.widget.Toast.LENGTH_SHORT
                                                    ).show()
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
                                        sparkleTaps >= 15 -> "✦ Overclocked local vibes!"
                                        sparkleTaps >= 10 -> "Pure local silicon, zero cloud."
                                        sparkleTaps >= 5 -> "All thoughts stay on-device ✦"
                                        else -> baseGreeting
                                    }
                                    com.kairo.agent.ui.components.LandingBlurText(
                                        text = greeting,
                                        color = GeminiTextPrimary,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 26.sp, fontWeight = FontWeight.Normal)
                                    )

                                    if (state.isGenerating || state.isThermallyThrottled) {
                    val tempStr = if (state.deviceTempC > 0f) "${"%.1f".format(state.deviceTempC)}°C • " else ""
                    Surface(
                        color = if (state.isThermallyThrottled) Color(0xFF4A1E24) else GeminiPillBg,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (state.isThermallyThrottled) "⚠ Thermal Guard: $tempStr${state.thermalLabel}" else "Device: $tempStr${state.thermalLabel}",
                            color = if (state.isThermallyThrottled) Color(0xFFF28B82) else GeminiTextSecondary,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                val slashOrAtQuery = remember(draft) {
                    val m = Regex("""(?:^|\s)([/@])([a-z_]*)$""").find(draft)
                    m?.let { it.groupValues[1] to it.groupValues[2] }
                }
                if (slashOrAtQuery != null) {
                    val (sigil, prefix) = slashOrAtQuery
                    val allTools = listOf(
                        "get_weather" to "Live local weather",
                        "get_current_time" to "Exact local time",
                        "run_python_script" to "Run Python math/script",
                        "find_local_image" to "Attach photo from device",
                        "search_ephemeral_memory" to "7-day clipboard/screen memory",
                        "web_search" to "In-app search",
                        "get_health_summary" to "Health Connect insights",
                        "call_person" to "Call contact",
                        "send_whatsapp" to "Send WhatsApp message"
                    ).filter { it.first.contains(prefix, ignoreCase = true) }
                    if (allTools.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            allTools.forEach { (toolName, desc) ->
                                AssistChip(
                                    onClick = {
                                        draft = draft.replace(Regex("""([/@])[a-z_]*$"""), "$sigil$toolName ")
                                    },
                                    label = { Text("$sigil$toolName • $desc", color = GeminiAccentBlue, style = MaterialTheme.typography.labelSmall) },
                                    colors = AssistChipDefaults.assistChipColors(containerColor = GeminiPillBg),
                                    border = null
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = showIdleEasterEgg) {
                                        Surface(color = GeminiPillBg, shape = RoundedCornerShape(50)) {
                                            Text(
                                                text = "You still there? 👀",
                                                color = GeminiAccentBlue,
                                                style = MaterialTheme.typography.labelMedium,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                            )
                                        }
                                    }

                                    // Example prompts right after setup / on empty screen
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
                                                label = { Text(example, color = GeminiTextPrimary, style = MaterialTheme.typography.labelMedium) },
                                                colors = AssistChipDefaults.assistChipColors(containerColor = GeminiPillBg),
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
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                items(turnsToRender.size) { idx ->
                                    val turn = turnsToRender[idx]
                                    val sparkleModifier = if (idx == 0) {
                                        Modifier.sharedElement(
                                            sharedContentState = rememberSharedContentState(key = "kairo_sparkle"),
                                            animatedVisibilityScope = this@AnimatedContent
                                        )
                                    } else {
                                        Modifier
                                    }
                                    Box(modifier = Modifier.animateItem()) {
                                        ConversationTurnItem(
                                            turn = turn,
                                            sparkleModifier = sparkleModifier,
                                            onSpeak = { onSpeakResponse(turn.response) },
                                            onRegenerate = { onRegenerateTurn(idx) },
                                            onSelectVersion = { ver -> onSelectTurnVersion(idx, ver) },
                                            onThinkHarder = { onThinkHarder(turn.prompt) }
                                        )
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
                                Icon(Icons.Default.Policy, contentDescription = null, tint = GeminiAccentBlue, modifier = Modifier.size(16.dp))
                                Text(
                                    text = stringResource(R.string.incognito_banner),
                                    color = GeminiAccentBlue,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            TextButton(onClick = onNewChat, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                Text(stringResource(R.string.exit_incognito), color = GeminiTextPrimary, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                if (state.isGenerating || state.isThermallyThrottled) {
                    val tempStr = if (state.deviceTempC > 0f) "${"%.1f".format(state.deviceTempC)}°C • " else ""
                    Surface(
                        color = if (state.isThermallyThrottled) Color(0xFF4A1E24) else GeminiPillBg,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (state.isThermallyThrottled) "⚠ Thermal Guard: $tempStr${state.thermalLabel}" else "Device: $tempStr${state.thermalLabel}",
                            color = if (state.isThermallyThrottled) Color(0xFFF28B82) else GeminiTextSecondary,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                val slashOrAtQuery = remember(draft) {
                    val m = Regex("""(?:^|\s)([/@])([a-z_]*)$""").find(draft)
                    m?.let { it.groupValues[1] to it.groupValues[2] }
                }
                if (slashOrAtQuery != null) {
                    val (sigil, prefix) = slashOrAtQuery
                    val allTools = listOf(
                        "get_weather" to "Live local weather",
                        "get_current_time" to "Exact local time",
                        "run_python_script" to "Run Python math/script",
                        "find_local_image" to "Attach photo from device",
                        "search_ephemeral_memory" to "7-day clipboard/screen memory",
                        "web_search" to "In-app search",
                        "get_health_summary" to "Health Connect insights",
                        "call_person" to "Call contact",
                        "send_whatsapp" to "Send WhatsApp message"
                    ).filter { it.first.contains(prefix, ignoreCase = true) }
                    if (allTools.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            allTools.forEach { (toolName, desc) ->
                                AssistChip(
                                    onClick = {
                                        draft = draft.replace(Regex("""([/@])[a-z_]*$"""), "$sigil$toolName ")
                                    },
                                    label = { Text("$sigil$toolName • $desc", color = GeminiAccentBlue, style = MaterialTheme.typography.labelSmall) },
                                    colors = AssistChipDefaults.assistChipColors(containerColor = GeminiPillBg),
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
                                val personaLabel = when (persona) {
                                    AgentPersona.DEFAULT -> stringResource(R.string.persona_default)
                                    AgentPersona.ROAST -> stringResource(R.string.persona_roast)
                                    AgentPersona.TLDR -> stringResource(R.string.persona_tldr)
                                    AgentPersona.DEV -> stringResource(R.string.persona_dev)
                                    AgentPersona.GRAMMAR -> stringResource(R.string.persona_grammar)
                                    AgentPersona.CHESS -> stringResource(R.string.persona_chess)
                                }
                                FilterChip(
                                    selected = state.selectedPersona == persona,
                                    onClick = { onSelectPersona(persona) },
                                    label = { Text(personaLabel, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = GeminiPillBg,
                                        selectedContainerColor = GeminiAccentBlue.copy(alpha = 0.22f),
                                        labelColor = GeminiTextSecondary,
                                        selectedLabelColor = GeminiAccentBlue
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
                                        showQuickActions = false
                                        if (promptText.endsWith(" ")) draft = promptText
                                        else onSendPrompt(promptText)
                                    },
                                    label = { Text(label, color = GeminiTextPrimary) },
                                    colors = AssistChipDefaults.assistChipColors(containerColor = GeminiChipBg),
                                    border = null
                                )
                            }
                        }
                    }
                }

                if (attachedImage != null) {
                    Surface(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        color = GeminiChipBg,
                        shape = kairoCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                bitmap = attachedImage.asImageBitmap(),
                                contentDescription = "Selected image",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))
                            )
                            Text(stringResource(R.string.image_attached), color = GeminiTextPrimary, style = MaterialTheme.typography.labelMedium)
                            IconButton(onClick = onClearImage, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Remove image", tint = GeminiTextSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                val submitDraft = {
                    val trimmed = draft.trim()
                    if (trimmed.isNotEmpty() || attachedImage != null) {
                        onSendPrompt(trimmed.ifEmpty { "Describe this image." })
                        draft = ""
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .animatedAiBorder(isActive = state.isGenerating, cornerRadius = 28.dp),
                    shape = RoundedCornerShape(28.dp),
                    color = palette.pill
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showQuickActions = !showQuickActions }) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "Modes & suggestions",
                                tint = if (showQuickActions || state.selectedPersona != AgentPersona.DEFAULT) GeminiAccentBlue else GeminiTextPrimary
                            )
                        }
                        IconButton(onClick = onPickImage) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Upload image", tint = GeminiAccentBlue)
                        }
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            textStyle = if (com.kairo.agent.ui.theme.LocalSesl9Enabled.current) MaterialTheme.typography.bodyLarge.copy(color = GeminiTextPrimary) else TextStyle(color = GeminiTextPrimary, fontSize = 16.sp),
                            cursorBrush = SolidColor(GeminiAccentBlue),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitDraft() }),
                            maxLines = 4,
                            modifier = Modifier.weight(1f),
                            decorationBox = { innerTextField ->
                                if (draft.isEmpty()) {
                                    if (isListening) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ListeningWaveformIndicator()
                                            Text(stringResource(R.string.listening), color = GeminiAccentBlue, fontSize = 16.sp)
                                        }
                                    } else {
                                        Text(stringResource(R.string.ask_kairo), color = GeminiTextSecondary, fontSize = 16.sp)
                                    }
                                }
                                innerTextField()
                            }
                        )
                        IconButton(onClick = onMicClick) {
                            Icon(
                                imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = "Voice input",
                                tint = if (isListening) GeminiListeningRed else GeminiTextPrimary
                            )
                        }
                        val canSend = draft.isNotBlank() || attachedImage != null
                        val sendScale by animateFloatAsState(
                            targetValue = if (canSend) 1.06f else 0.96f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "send_scale"
                        )
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .scale(sendScale)
                                .clip(CircleShape)
                                .background(if (canSend) GeminiAccentBlue else GeminiChipBg)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(color = Color.White),
                                    enabled = canSend,
                                    onClick = submitDraft
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowUpward,
                                contentDescription = "Send",
                                tint = if (canSend) GeminiBgTop else GeminiTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showModelSheet) {
        val modelSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val travelPx = with(LocalDensity.current) { 420.dp.toPx() }
        LaunchedEffect(modelSheetState) {
            androidx.compose.runtime.snapshotFlow {
                runCatching { modelSheetState.requireOffset() }.getOrNull()
            }.collect { offset ->
                if (offset != null && travelPx > 0f) {
                    liveSheetFraction = (1f - (offset / travelPx)).coerceIn(0f, 1f)
                }
            }
        }
        ModalBottomSheet(
            sheetState = modelSheetState,
            onDismissRequest = {
                liveSheetFraction = 0f
                showModelSheet = false
            },
            containerColor = com.kairo.agent.ui.components.pluginSurfaceColor(GeminiDrawerBg),
            contentColor = GeminiTextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    val headerTitle = when (state.settings.backendMode) {
                        com.kairo.agent.data.EngineBackendMode.CLOUD_AI -> "Kairo • Cloud (${state.settings.cloudModelName})"
                        com.kairo.agent.data.EngineBackendMode.LOCAL_HTTP -> "Kairo • ${state.settings.localModelName}"
                        else -> "Kairo • Powered by Gemma 4"
                    }
                    Text(headerTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onRefreshStatus) { Text(stringResource(R.string.refresh), color = GeminiAccentBlue) }
                }

                if (state.settings.backendMode == com.kairo.agent.data.EngineBackendMode.CLOUD_AI) {
                    Surface(color = Color(0xFF4A1E24), shape = kairoCornerShape(14.dp)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.cloud_ai_active, state.settings.cloudModelName), color = Color(0xFFF28B82), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.cloud_ai_privacy_warning), color = GeminiTextSecondary, style = MaterialTheme.typography.bodySmall)
                            Button(
                                onClick = { onUpdateSettings(state.settings.copy(backendMode = com.kairo.agent.data.EngineBackendMode.AUTO)) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(stringResource(R.string.btn_disable_cloud)) }
                        }
                    }
                }

                val statusText = when {
                    state.settings.backendMode == com.kairo.agent.data.EngineBackendMode.CLOUD_AI -> "Using external Cloud AI (${state.settings.cloudEndpointUrl})"
                    state.settings.backendMode == com.kairo.agent.data.EngineBackendMode.LOCAL_HTTP -> "Using Local HTTP (${state.settings.localEndpointUrl})"
                    state.settings.bypassCompatibility -> "Bypass Mode active (${state.settings.backendMode.name})"
                    state.availability == ModelAvailability.CHECKING -> "Checking AICore availability..."
                    state.availability == ModelAvailability.AVAILABLE -> "Gemma 4 is ready on-device"
                    state.availability == ModelAvailability.DOWNLOADABLE -> "Gemma 4 is ready to download"
                    state.availability == ModelAvailability.DOWNLOADING -> "Downloading Gemma 4..."
                    else -> "AICore unavailable (tap Settings)"
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.availability == ModelAvailability.CHECKING || state.isWarmingUp) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                    Text(statusText, color = GeminiTextPrimary)
                }

                if (state.availability == ModelAvailability.DOWNLOADING && state.totalDownloadBytes > 0L) {
                    LinearProgressIndicator(progress = { (state.downloadProgressBytes.toFloat() / state.totalDownloadBytes.toFloat()).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                }

                // AICore Model Selector (Auto + discovered Stable/Preview Fast/Full models)
                Text(stringResource(R.string.aicore_model_title), color = GeminiAccentBlue, style = MaterialTheme.typography.labelLarge)
                Surface(
                    color = Color(0xFF141619),
                    shape = kairoCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val selectedProfile = state.settings.aiCoreModelProfile
                        val autoSelected = selectedProfile == AiCoreModelProfile.AUTO
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(kairoCornerShape(12.dp))
                                .background(if (autoSelected) Color(0xFF1E2A45) else Color.Transparent)
                                .clickable {
                                    onUpdateSettings(state.settings.copy(aiCoreModelProfile = AiCoreModelProfile.AUTO))
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.aicore_auto_label), color = GeminiTextPrimary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(stringResource(R.string.aicore_auto_sub), color = GeminiTextSecondary, style = MaterialTheme.typography.labelSmall)
                            }
                            if (autoSelected) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = GeminiAccentBlue, modifier = Modifier.size(18.dp))
                            }
                        }

                        state.availableAiCoreModels.forEach { option ->
                            val isSelected = selectedProfile == option.profile
                            val isAvailable = option.availability == ModelAvailability.AVAILABLE
                            val isDownloadable = option.availability == ModelAvailability.DOWNLOADABLE
                            val statusLabel = when (option.availability) {
                                ModelAvailability.AVAILABLE -> "Available"
                                ModelAvailability.DOWNLOADABLE -> "Downloadable"
                                ModelAvailability.DOWNLOADING -> "Downloading"
                                ModelAvailability.CHECKING -> "Checking"
                                ModelAvailability.UNAVAILABLE -> "Unavailable"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(kairoCornerShape(12.dp))
                                    .background(if (isSelected) Color(0xFF1E2A45) else Color.Transparent)
                                    .clickable(enabled = isAvailable || isDownloadable || isSelected) {
                                        onUpdateSettings(state.settings.copy(aiCoreModelProfile = option.profile))
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        option.baseModelName ?: option.label,
                                        color = if (isAvailable || isDownloadable) GeminiTextPrimary else GeminiTextSecondary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${option.label} • $statusLabel",
                                        color = if (isAvailable) Color(0xFF81C784) else GeminiTextSecondary,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                if (isSelected) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = GeminiAccentBlue, modifier = Modifier.size(18.dp))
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
                    accentColor = GeminiAccentBlue
                )

                OutlinedButton(
                    onClick = {
                        showModelSheet = false
                        onOpenAssistantSettings()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_set_digital_assistant))
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showConnectionsSheet) {
        val ctx = LocalContext.current
        val micGranted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val contactsGranted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val locationGranted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val callGranted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val notifGranted = com.kairo.agent.service.NotificationCatchUpStore.isAccessGranted(ctx)
        val writeSettingsGranted = Settings.System.canWrite(ctx)

        var pendingDisclosure by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }
        pendingDisclosure?.let { (title, body, proceed) ->
            com.kairo.agent.ui.components.KairoAlertDialog(
                onDismissRequest = { pendingDisclosure = null },
                containerColor = com.kairo.agent.ui.components.pluginSurfaceColor(GeminiDrawerBg),
                titleContentColor = GeminiTextPrimary,
                textContentColor = GeminiTextSecondary,
                title = { Text(title, fontWeight = FontWeight.SemiBold) },
                text = { Text(body) },
                confirmButton = {
                    Button(onClick = {
                        pendingDisclosure = null
                        proceed()
                    }) { Text(stringResource(R.string.perm_continue)) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDisclosure = null }) { Text(stringResource(R.string.cancel), color = GeminiTextSecondary) }
                }
            )
        }

        val connSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val connTravelPx = with(LocalDensity.current) { 420.dp.toPx() }
        LaunchedEffect(connSheetState) {
            androidx.compose.runtime.snapshotFlow {
                runCatching { connSheetState.requireOffset() }.getOrNull()
            }.collect { offset ->
                if (offset != null && connTravelPx > 0f) {
                    liveSheetFraction = (1f - (offset / connTravelPx)).coerceIn(0f, 1f)
                }
            }
        }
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

        ModalBottomSheet(sheetState = connSheetState, onDismissRequest = { liveSheetFraction = 0f; showConnectionsSheet = false }, containerColor = com.kairo.agent.ui.components.pluginSurfaceColor(GeminiDrawerBg), contentColor = GeminiTextPrimary) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.connections_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.connections_body), style = MaterialTheme.typography.bodySmall, color = GeminiTextSecondary)

                ConnectionPermRow(stringResource(R.string.conn_perm_microphone), stringResource(R.string.conn_perm_microphone_sub), micGranted) {
                    pendingDisclosure = Triple(micDiscTitle, micDiscBody, onMicClick)
                }
                ConnectionPermRow(stringResource(R.string.conn_perm_location), stringResource(R.string.conn_perm_location_sub), locationGranted) {
                    pendingDisclosure = Triple(locDiscTitle, locDiscBody, onGrantLocation)
                }
                ConnectionPermRow(stringResource(R.string.conn_perm_contacts), stringResource(R.string.conn_perm_contacts_sub), contactsGranted) {
                    pendingDisclosure = Triple(contactsDiscTitle, contactsDiscBody, onGrantContacts)
                }
                ConnectionPermRow(stringResource(R.string.conn_perm_calling), stringResource(R.string.conn_perm_calling_sub), callGranted) {
                    pendingDisclosure = Triple(callDiscTitle, callDiscBody, onGrantCall)
                }
                ConnectionPermRow(stringResource(R.string.conn_perm_notifications), stringResource(R.string.conn_perm_notifications_sub), notifGranted) {
                    pendingDisclosure = Triple(notifDiscTitle, notifDiscBody, onOpenNotificationAccess)
                }
                ConnectionPermRow(stringResource(R.string.conn_perm_health), stringResource(R.string.conn_perm_health_sub), state.healthConnectGranted) {
                    pendingDisclosure = Triple(healthDiscTitle, healthDiscBody, onGrantHealthConnect)
                }
                ConnectionPermRow(stringResource(R.string.conn_perm_brightness), stringResource(R.string.conn_perm_brightness_sub), writeSettingsGranted) {
                    pendingDisclosure = Triple(brightDiscTitle, brightDiscBody) {
                        val pkgIntent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                        val fallbackIntent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
                        val target = if (pkgIntent.resolveActivity(ctx.packageManager) != null) pkgIntent else fallbackIntent
                        ctx.startActivity(target)
                    }
                }

                HorizontalDivider(color = Color(0xFF232528), modifier = Modifier.padding(vertical = 4.dp))

                SetupSwitchRow(
                    title = stringResource(R.string.conn_perm_root_title),
                    subtitle = stringResource(R.string.conn_perm_root_sub),
                    checked = state.settings.rootPowerMode,
                    onCheckedChange = { onUpdateSettings(state.settings.copy(rootPowerMode = it)) }
                )
                SetupSwitchRow(
                    title = stringResource(R.string.conn_perm_nerd_title),
                    subtitle = stringResource(R.string.conn_perm_nerd_sub),
                    checked = state.settings.showNerdStats,
                    onCheckedChange = { onUpdateSettings(state.settings.copy(showNerdStats = it)) }
                )
                SetupSwitchRow(
                    title = stringResource(R.string.conn_perm_mini_title),
                    subtitle = stringResource(R.string.conn_perm_mini_sub),
                    checked = state.settings.miniModeOverlay,
                    onCheckedChange = { onUpdateSettings(state.settings.copy(miniModeOverlay = it)) }
                )

                HorizontalDivider(color = Color(0xFF232528), modifier = Modifier.padding(vertical = 4.dp))
                Text(stringResource(R.string.connected_apps_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = GeminiAccentBlue)
                Text(
                    stringResource(R.string.connected_apps_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = GeminiTextSecondary
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showReleaseNotesSheet) {
        var selectedVersionFilter by remember { mutableStateOf<String?>(null) }
        val releaseSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val releaseTravelPx = with(LocalDensity.current) { 420.dp.toPx() }
        LaunchedEffect(releaseSheetState) {
            androidx.compose.runtime.snapshotFlow {
                runCatching { releaseSheetState.requireOffset() }.getOrNull()
            }.collect { offset ->
                if (offset != null && releaseTravelPx > 0f) {
                    liveSheetFraction = (1f - (offset / releaseTravelPx)).coerceIn(0f, 1f)
                }
            }
        }
        ModalBottomSheet(
            sheetState = releaseSheetState,
            onDismissRequest = {
                liveSheetFraction = 0f
                showReleaseNotesSheet = false
            },
            containerColor = com.kairo.agent.ui.components.pluginSurfaceColor(GeminiDrawerBg),
            contentColor = GeminiTextPrimary
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.release_notes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = onFetchReleaseNotes, enabled = !state.isLoadingReleaseNotes) {
                        Text(if (state.isLoadingReleaseNotes) stringResource(R.string.release_notes_loading) else stringResource(R.string.refresh), color = GeminiAccentBlue)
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
                    Text(state.releaseNotesError, style = MaterialTheme.typography.bodySmall, color = GeminiTextSecondary)
                    OutlinedButton(
                        onClick = { onOpenUrl(UpdateChecker.RELEASES_PAGE_URL) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.btn_open_github_releases)) }
                } else if (state.releaseNotes.isEmpty()) {
                    Text(stringResource(R.string.no_releases_loaded), style = MaterialTheme.typography.bodySmall, color = GeminiTextSecondary)
                } else {
                    val filteredNotes = if (selectedVersionFilter == null) state.releaseNotes
                    else state.releaseNotes.filter { it.tagName == selectedVersionFilter }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredNotes, key = { it.tagName }) { rel ->
                            Surface(color = GeminiPillBg, shape = kairoCornerShape(14.dp)) {
                                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(rel.title, color = GeminiAccentBlue, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(rel.publishedDate, color = GeminiTextSecondary, style = MaterialTheme.typography.labelSmall)
                                    }
                                    val bodyToRender = if (selectedVersionFilter != null) {
                                        extractVersionSection(rel.body, selectedVersionFilter!!)
                                    } else {
                                        rel.body
                                    }
                                    if (bodyToRender.isNotBlank()) {
                                        RichResponseText(text = bodyToRender, textColor = GeminiTextPrimary)
                                    }
                                    if (rel.apkUrl != null) {
                                        TextButton(onClick = { onOpenUrl(rel.apkUrl) }) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(stringResource(R.string.btn_download_apk), color = GeminiAccentBlue)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showMemorySheet) {
        var newMemoryText by remember { mutableStateOf("") }
        val memSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val memTravelPx = with(LocalDensity.current) { 420.dp.toPx() }
        LaunchedEffect(memSheetState) {
            androidx.compose.runtime.snapshotFlow {
                runCatching { memSheetState.requireOffset() }.getOrNull()
            }.collect { offset ->
                if (offset != null && memTravelPx > 0f) {
                    liveSheetFraction = (1f - (offset / memTravelPx)).coerceIn(0f, 1f)
                }
            }
        }
        ModalBottomSheet(sheetState = memSheetState, onDismissRequest = { liveSheetFraction = 0f; showMemorySheet = false }, containerColor = com.kairo.agent.ui.components.pluginSurfaceColor(GeminiDrawerBg), contentColor = GeminiTextPrimary) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.memory_sheet_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (state.memories.isNotEmpty()) {
                        TextButton(onClick = onClearMemories) { Text(stringResource(R.string.memory_clear_all), color = GeminiListeningRed) }
                    }
                }
                Text(stringResource(R.string.memory_body), style = MaterialTheme.typography.bodySmall, color = GeminiTextSecondary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newMemoryText,
                        onValueChange = { newMemoryText = it },
                        placeholder = { Text(stringResource(R.string.memory_add_placeholder), color = GeminiTextSecondary) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = kairoCornerShape(14.dp)
                    )
                    FilledTonalButton(onClick = {
                        if (newMemoryText.isNotBlank()) {
                            onAddMemory(newMemoryText)
                            newMemoryText = ""
                        }
                    }) { Text(stringResource(R.string.memory_save)) }
                }
                if (state.memories.isEmpty()) {
                    Text(stringResource(R.string.no_memories_yet), style = MaterialTheme.typography.bodyMedium, color = GeminiTextSecondary, modifier = Modifier.padding(vertical = 8.dp))
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.memories, key = { it.id }) { item ->
                            Surface(color = GeminiPillBg, shape = kairoCornerShape(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(item.fact, color = GeminiTextPrimary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { onDeleteMemory(item.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete memory", tint = GeminiTextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showPrivacySheet) {
        val privSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val privTravelPx = with(LocalDensity.current) { 420.dp.toPx() }
        LaunchedEffect(privSheetState) {
            androidx.compose.runtime.snapshotFlow {
                runCatching { privSheetState.requireOffset() }.getOrNull()
            }.collect { offset ->
                if (offset != null && privTravelPx > 0f) {
                    liveSheetFraction = (1f - (offset / privTravelPx)).coerceIn(0f, 1f)
                }
            }
        }
        ModalBottomSheet(sheetState = privSheetState, onDismissRequest = { liveSheetFraction = 0f; showPrivacySheet = false }, containerColor = com.kairo.agent.ui.components.pluginSurfaceColor(GeminiDrawerBg), contentColor = GeminiTextPrimary) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.privacy_sheet_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.privacy_local_label), style = MaterialTheme.typography.labelLarge, color = GeminiAccentBlue)
                Text(
                    stringResource(R.string.privacy_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = GeminiTextSecondary
                )
                Text(stringResource(R.string.terms_label), style = MaterialTheme.typography.labelLarge, color = GeminiAccentBlue)
                Text(stringResource(R.string.terms_body), style = MaterialTheme.typography.bodySmall, color = GeminiTextSecondary)
                HorizontalDivider(color = Color(0xFF232528))
                Text(stringResource(R.string.credits_source_label), style = MaterialTheme.typography.labelLarge, color = GeminiAccentBlue)
                Text(stringResource(R.string.credits_body), style = MaterialTheme.typography.bodySmall, color = GeminiTextSecondary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onOpenUrl("https://damanmikey.me/") }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.btn_damanmikey_me)) }
                    OutlinedButton(onClick = { onOpenUrl("https://github.com/DaDevMikey/Kairo") }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.btn_source_code)) }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showSettingsScreen) {
        SettingsScreen(
            state = state,
            wakeWordEnabled = wakeWordEnabled,
            onBack = { showSettingsScreen = false },
            onUpdateSettings = onUpdateSettings,
            onToggleWakeWord = onToggleWakeWord,
            onOpenMemory = {
                showSettingsScreen = false
                showMemorySheet = true
            },
            onOpenConnections = {
                showSettingsScreen = false
                showConnectionsSheet = true
            },
            onOpenReleaseNotes = {
                showSettingsScreen = false
                onFetchReleaseNotes()
                showReleaseNotesSheet = true
            },
            onCheckUpdates = { showUpdateScreen = true },
            onReplayTour = {
                showSettingsScreen = false
                introTourStep = 0
                showIntroTour = true
            },
            onOpenUrl = onOpenUrl
        )
    }

    AnimatedVisibility(
        visible = showUpdateScreen,
        enter = androidx.compose.animation.slideInHorizontally(initialOffsetX = { it / 3 }) + fadeIn(),
        exit = androidx.compose.animation.slideOutHorizontally(targetOffsetX = { it / 3 }) + fadeOut()
    ) {
        UpdateScreen(
            isChecking = state.isCheckingUpdates,
            updateStatus = state.updateStatus,
            onBack = { showUpdateScreen = false },
            onCheckUpdates = onCheckUpdates,
            onIgnoreVersion = { ver ->
                onUpdateSettings(state.settings.copy(ignoredUpdateVersion = ver))
            },
            onOpenUrl = onOpenUrl
        )
    }
}

@Composable
private fun ConnectionPermRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    Surface(color = GeminiPillBg, shape = kairoCornerShape(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = GeminiTextPrimary)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = GeminiTextSecondary)
            }
            if (granted) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ActionSuccessGreen, modifier = Modifier.size(16.dp))
                    Text(stringResource(R.string.perm_granted), color = ActionSuccessGreen, style = MaterialTheme.typography.labelMedium)
                }
            } else {
                FilledTonalButton(onClick = onAction) { Text(stringResource(R.string.perm_allow)) }
            }
        }
    }
}

@Composable
private fun SetupSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = GeminiTextPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = GeminiTextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, label = title)
    }
}

@Composable
private fun DrawerMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (com.kairo.agent.ui.theme.LocalSesl9Enabled.current) Modifier.padding(vertical = 3.dp) else Modifier)
            .clip(kairoCornerShape(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = GeminiAccentBlue),
                onClick = onClick
            )
            .then(if (com.kairo.agent.ui.theme.LocalSesl9Enabled.current) Modifier
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(22.dp))
                .heightIn(min = 52.dp) else Modifier)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = GeminiTextPrimary, modifier = Modifier.size(20.dp))
        Text(text = label, color = GeminiTextPrimary, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ConversationTurnItem(
    turn: ConversationTurn,
    sparkleModifier: Modifier = Modifier,
    onSpeak: () -> Unit = {},
    onRegenerate: () -> Unit = {},
    onSelectVersion: (Int) -> Unit = {},
    onThinkHarder: () -> Unit = {}
) {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }
    val responseBlur by animateDpAsState(
        targetValue = if (revealed) 0.dp else 8.dp,
        animationSpec = tween(320),
        label = "turn_blur"
    )

    Column(modifier = Modifier.fillMaxWidth().blur(responseBlur), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (turn.image != null) {
                Image(
                    bitmap = turn.image.asImageBitmap(),
                    contentDescription = "Uploaded image",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(140.dp).clip(kairoCornerShape(16.dp))
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(turn.prompt))
                        android.widget.Toast.makeText(context, "Prompt copied", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy prompt", tint = GeminiTextSecondary, modifier = Modifier.size(14.dp))
                }
                Surface(color = GeminiChipBg, shape = kairoCornerShape(20.dp), modifier = Modifier.widthIn(max = 280.dp)) {
                    SelectionContainer {
                        Text(turn.prompt, color = GeminiTextPrimary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                    }
                }
            }
        }

        var showSparkleMenu by remember { mutableStateOf(false) }
        val prefs = remember(context) { context.getSharedPreferences("kairo_settings", android.content.Context.MODE_PRIVATE) }
        var showSparkleTip by remember {
            mutableStateOf(!prefs.getBoolean("seen_sparkle_menu_tip", false))
        }
        val dismissTipAndOpenMenu = {
            if (showSparkleTip) {
                showSparkleTip = false
                prefs.edit().putBoolean("seen_sparkle_menu_tip", true).apply()
            }
            showSparkleMenu = true
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Box {
                @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
                Box(
                    modifier = sparkleModifier
                        .clip(CircleShape)
                        .then(
                            if (!turn.isStreaming && turn.response.isNotEmpty()) {
                                Modifier.combinedClickable(
                                    onClick = { dismissTipAndOpenMenu() },
                                    onLongClick = {
                                        android.widget.Toast.makeText(
                                            context,
                                            "Tap Kairo icon for Copy, Speak, Share & Report",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            } else {
                                Modifier
                            }
                        )
                        .padding(2.dp)
                ) {
                    GemmASparkleIcon(size = 22.dp, isAnimating = turn.isStreaming)
                }
                androidx.compose.material3.DropdownMenu(
                    expanded = showSparkleMenu,
                    onDismissRequest = { showSparkleMenu = false },
                    containerColor = GeminiChipBg
                ) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_copy_response), color = GeminiTextPrimary) },
                        leadingIcon = {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, tint = GeminiTextSecondary, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showSparkleMenu = false
                            clipboardManager.setText(AnnotatedString(turn.response))
                            android.widget.Toast.makeText(context, context.getString(R.string.response_copied_toast), android.widget.Toast.LENGTH_SHORT).show()
                        }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_read_aloud), color = GeminiTextPrimary) },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = GeminiTextSecondary, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showSparkleMenu = false
                            onSpeak()
                        }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_share), color = GeminiTextPrimary) },
                        leadingIcon = {
                            Icon(Icons.Default.Share, contentDescription = null, tint = GeminiTextSecondary, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showSparkleMenu = false
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, turn.response)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share via Kairo"))
                        }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_regenerate), color = GeminiTextPrimary) },
                        leadingIcon = {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = GeminiTextSecondary, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showSparkleMenu = false
                            onRegenerate()
                        }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(stringResource(R.string.think_harder_cd), color = GeminiAccentBlue) },
                        leadingIcon = {
                            Icon(Icons.Default.Psychology, contentDescription = null, tint = GeminiAccentBlue, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showSparkleMenu = false
                            onThinkHarder()
                        }
                    )
                    HorizontalDivider(color = GeminiTextSecondary.copy(alpha = 0.25f))
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_report), color = Color(0xFFF28B82)) },
                        leadingIcon = {
                            Icon(Icons.Default.Flag, contentDescription = null, tint = Color(0xFFF28B82), modifier = Modifier.size(18.dp))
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
                                appendLine("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} (Android ${android.os.Build.VERSION.RELEASE})")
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
                            clipboardManager.setText(AnnotatedString(reportBody))
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.report_copied_toast),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                            val mailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                data = android.net.Uri.parse("mailto:")
                                putExtra(Intent.EXTRA_EMAIL, arrayOf("contact@damanmikey.me"))
                                putExtra(Intent.EXTRA_SUBJECT, "Kairo AI Response Report (v$pkgVersion)")
                                putExtra(Intent.EXTRA_TEXT, reportBody)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(mailIntent, context.getString(R.string.menu_report)))
                            }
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
                        color = GeminiChipBg.copy(alpha = 0.88f),
                        shape = kairoCornerShape(10.dp),
                        modifier = Modifier.clickable { dismissTipAndOpenMenu() }
                    ) {
                        Text(
                            text = "Tip: Tap the Kairo icon for Copy, Speak, Share & Report",
                            color = GeminiAccentBlue,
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
                        Surface(color = GeminiChipBg, shape = kairoCornerShape(12.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (turn.actionSuccess) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (turn.actionSuccess) ActionSuccessGreen else ActionErrorRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(summary, color = GeminiTextPrimary, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                var wasStreaming by remember { mutableStateOf(turn.isStreaming) }
                var shineTrigger by remember { mutableStateOf(false) }
                LaunchedEffect(turn.isStreaming) {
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
                            text = if (turn.isStreaming) "${turn.response} ▌" else turn.response,
                            textColor = GeminiTextPrimary,
                            isStreaming = turn.isStreaming,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }

                if (turn.responseImage != null) {
                    Image(
                        bitmap = turn.responseImage.asImageBitmap(),
                        contentDescription = "Attached image from Kairo",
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
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Text("‹", color = GeminiTextSecondary)
                        }
                        Text(
                            text = "${turn.selectedVersionIndex + 1}/${turn.versions.size}",
                            color = GeminiTextSecondary,
                            style = MaterialTheme.typography.labelSmall
                        )
                        TextButton(
                            onClick = { onSelectVersion(turn.selectedVersionIndex + 1) },
                            enabled = turn.selectedVersionIndex < turn.versions.lastIndex,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Text("›", color = GeminiTextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TwoLineMenuIcon() {
    if (com.kairo.agent.ui.theme.LocalSesl9Enabled.current) {
        androidx.compose.material3.Icon(
            androidx.compose.ui.res.painterResource(dev.oneuiproject.oneui.R.drawable.ic_oui_drawer),
            contentDescription = "Open navigation", tint = GeminiTextPrimary
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(4.dp)) {
        Box(modifier = Modifier.width(18.dp).height(2.dp).background(GeminiTextPrimary, RoundedCornerShape(1.dp)))
        Box(modifier = Modifier.width(18.dp).height(2.dp).background(GeminiTextPrimary, RoundedCornerShape(1.dp)))
    }
}

private fun openDefaultAssistantSettings(context: Context) {
    val voiceIntent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
    val fallbackIntent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
    context.startActivity(if (voiceIntent.resolveActivity(context.packageManager) != null) voiceIntent else fallbackIntent)
}

@Preview(showBackground = true, showSystemUi = true)
private fun extractVersionSection(body: String, tagName: String): String {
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
