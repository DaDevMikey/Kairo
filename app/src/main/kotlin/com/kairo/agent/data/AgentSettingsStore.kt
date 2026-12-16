package com.kairo.agent.data

import android.content.Context
import java.security.SecureRandom

enum class EngineBackendMode {
    AUTO,
    AICORE,
    LOCAL_HTTP,
    CLOUD_AI
}

enum class AiCoreModelProfile(val label: String) {
    AUTO("Auto (Best Available)"),
    STABLE_FULL("Stable • Full"),
    STABLE_FAST("Stable • Fast"),
    PREVIEW_FULL("Preview • Full"),
    PREVIEW_FAST("Preview • Fast")
}

data class AgentSettings(
    val hasCompletedOnboarding: Boolean = false,
    val bypassCompatibility: Boolean = false,
    val rootPowerMode: Boolean = false,
    val showNerdStats: Boolean = true,
    val typingHapticsEnabled: Boolean = true,
    val miniModeOverlay: Boolean = false,
    val backendMode: EngineBackendMode = EngineBackendMode.AICORE,
    val aiCoreModelProfile: AiCoreModelProfile = AiCoreModelProfile.AUTO,
    val localEndpointUrl: String = "http://127.0.0.1:8080/v1/chat/completions",
    val localModelName: String = "gemma-4",
    val cloudEndpointUrl: String = "https://api.openai.com/v1/chat/completions",
    val cloudApiKey: String = "",
    val cloudModelName: String = "gpt-4o-mini",
    val mcpServerUrls: String = "",
    val multiAgentEnabled: Boolean = false,
    val checkUpdatesOnStartup: Boolean = false,
    val autoCheckPluginUpdates: Boolean = false,
    val lastPluginUpdateCheckMs: Long = 0L,
    val ignoredUpdateVersion: String = "",
    val remoteControlEnabled: Boolean = false,
    val remoteControlPort: Int = 8765,
    val remoteControlPin: String = "",
    val appLanguage: String = "en",
    val preferredLanguage: String = "en",
    val suppressedExternalWarnings: Set<String> = emptySet(),
    val disabledConnections: Set<String> = emptySet(),
    val showDebugShortcut: Boolean = false,
    val autoDismissExternalWarnings: Boolean = false,
    val appIconMode: AppIconMode = AppIconMode.AUTO,
    val adaptInAppIcon: Boolean = false,
    val christmasSnowOverlay: Boolean = true,
    val debugEasterEggOverride: String = "",
    val debugDateMonth: Int = 0,
    val debugDateDay: Int = 0
)

/**
 * Persists onboarding completion, power-user, compatibility bypass, and local model backend settings.
 */
class AgentSettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("kairo_settings", Context.MODE_PRIVATE)

    fun load(): AgentSettings = AgentSettings(
        hasCompletedOnboarding = prefs.getBoolean(KEY_ONBOARDING, false),
        bypassCompatibility = prefs.getBoolean(KEY_BYPASS, false),
        rootPowerMode = prefs.getBoolean(KEY_ROOT_POWER, false),
        showNerdStats = prefs.getBoolean(KEY_NERD_STATS, true),
        typingHapticsEnabled = prefs.getBoolean(KEY_TYPING_HAPTICS, true),
        miniModeOverlay = prefs.getBoolean(KEY_MINI_MODE, false),
        backendMode = runCatching {
            EngineBackendMode.valueOf(prefs.getString(KEY_BACKEND, EngineBackendMode.AICORE.name) ?: EngineBackendMode.AICORE.name)
        }.getOrDefault(EngineBackendMode.AICORE),
        aiCoreModelProfile = runCatching {
            AiCoreModelProfile.valueOf(prefs.getString(KEY_AICORE_PROFILE, AiCoreModelProfile.AUTO.name) ?: AiCoreModelProfile.AUTO.name)
        }.getOrDefault(AiCoreModelProfile.AUTO),
        localEndpointUrl = prefs.getString(KEY_LOCAL_URL, "http://127.0.0.1:8080/v1/chat/completions")
            ?: "http://127.0.0.1:8080/v1/chat/completions",
        localModelName = prefs.getString(KEY_LOCAL_MODEL, "gemma-4") ?: "gemma-4",
        cloudEndpointUrl = prefs.getString(KEY_CLOUD_URL, "https://api.openai.com/v1/chat/completions")
            ?: "https://api.openai.com/v1/chat/completions",
        cloudApiKey = prefs.getString(KEY_CLOUD_KEY, "") ?: "",
        cloudModelName = prefs.getString(KEY_CLOUD_MODEL, "gpt-4o-mini") ?: "gpt-4o-mini",
        mcpServerUrls = prefs.getString(KEY_MCP_URLS, "") ?: "",
        multiAgentEnabled = prefs.getBoolean(KEY_MULTI_AGENT, false),
        checkUpdatesOnStartup = prefs.getBoolean(KEY_CHECK_UPDATES_STARTUP, false),
        autoCheckPluginUpdates = prefs.getBoolean(KEY_AUTO_CHECK_PLUGIN_UPDATES, false),
        lastPluginUpdateCheckMs = prefs.getLong(KEY_LAST_PLUGIN_UPDATE_CHECK_MS, 0L),
        ignoredUpdateVersion = prefs.getString(KEY_IGNORED_UPDATE_VER, "") ?: "",
        remoteControlEnabled = prefs.getBoolean(KEY_REMOTE_ENABLED, false),
        remoteControlPort = prefs.getInt(KEY_REMOTE_PORT, 8765),
        remoteControlPin = prefs.getString(KEY_REMOTE_PIN, "") ?: "",
        appLanguage = prefs.getString(KEY_APP_LANG, "en") ?: "en",
        preferredLanguage = prefs.getString(KEY_LANG, "en") ?: "en",
        suppressedExternalWarnings = prefs.getStringSet(KEY_SUPPRESSED_EXTERNAL_WARNINGS, emptySet())
            ?.toSet()
            .orEmpty(),
        disabledConnections = prefs.getStringSet(KEY_DISABLED_CONNECTIONS, emptySet())
            ?.toSet()
            .orEmpty(),
        showDebugShortcut = prefs.getBoolean(KEY_SHOW_DEBUG_SHORTCUT, false),
        autoDismissExternalWarnings = prefs.getBoolean(KEY_AUTO_DISMISS_EXT_WARNINGS, false),
        appIconMode = AppIconMode.fromStorageKey(prefs.getString(KEY_APP_ICON_MODE, AppIconMode.AUTO.storageKey)),
        adaptInAppIcon = prefs.getBoolean(KEY_ADAPT_IN_APP_ICON, false),
        christmasSnowOverlay = prefs.getBoolean(KEY_CHRISTMAS_SNOW_OVERLAY, true),
        debugEasterEggOverride = prefs.getString(KEY_DEBUG_EASTER_EGG_OVERRIDE, "") ?: "",
        debugDateMonth = prefs.getInt(KEY_DEBUG_DATE_MONTH, 0),
        debugDateDay = prefs.getInt(KEY_DEBUG_DATE_DAY, 0)
    )

    fun save(settings: AgentSettings): AgentSettings = synchronized(REMOTE_CREDENTIAL_LOCK) {
        val persistedRemoteCredential = prefs.getString(KEY_REMOTE_PIN, "").orEmpty()
        prefs.edit()
            .putBoolean(KEY_ONBOARDING, settings.hasCompletedOnboarding)
            .putBoolean(KEY_BYPASS, settings.bypassCompatibility)
            .putBoolean(KEY_ROOT_POWER, settings.rootPowerMode)
            .putBoolean(KEY_NERD_STATS, settings.showNerdStats)
            .putBoolean(KEY_TYPING_HAPTICS, settings.typingHapticsEnabled)
            .putBoolean(KEY_MINI_MODE, settings.miniModeOverlay)
            .putString(KEY_BACKEND, settings.backendMode.name)
            .putString(KEY_AICORE_PROFILE, settings.aiCoreModelProfile.name)
            .putString(KEY_LOCAL_URL, settings.localEndpointUrl)
            .putString(KEY_LOCAL_MODEL, settings.localModelName)
            .putString(KEY_CLOUD_URL, settings.cloudEndpointUrl)
            .putString(KEY_CLOUD_KEY, settings.cloudApiKey)
            .putString(KEY_CLOUD_MODEL, settings.cloudModelName)
            .putString(KEY_MCP_URLS, settings.mcpServerUrls)
            .putBoolean(KEY_MULTI_AGENT, settings.multiAgentEnabled)
            .putBoolean(KEY_CHECK_UPDATES_STARTUP, settings.checkUpdatesOnStartup)
            .putBoolean(KEY_AUTO_CHECK_PLUGIN_UPDATES, settings.autoCheckPluginUpdates)
            .putLong(KEY_LAST_PLUGIN_UPDATE_CHECK_MS, settings.lastPluginUpdateCheckMs)
            .putString(KEY_IGNORED_UPDATE_VER, settings.ignoredUpdateVersion)
            .putBoolean(KEY_REMOTE_ENABLED, settings.remoteControlEnabled)
            .putInt(KEY_REMOTE_PORT, settings.remoteControlPort)
            .putString(KEY_APP_LANG, settings.appLanguage)
            .putString(KEY_LANG, settings.preferredLanguage)
            .putStringSet(KEY_SUPPRESSED_EXTERNAL_WARNINGS, settings.suppressedExternalWarnings.toSet())
            .putStringSet(KEY_DISABLED_CONNECTIONS, settings.disabledConnections.toSet())
            .putBoolean(KEY_SHOW_DEBUG_SHORTCUT, settings.showDebugShortcut)
            .putBoolean(KEY_AUTO_DISMISS_EXT_WARNINGS, settings.autoDismissExternalWarnings)
            .putString(KEY_APP_ICON_MODE, settings.appIconMode.storageKey)
            .putBoolean(KEY_ADAPT_IN_APP_ICON, settings.adaptInAppIcon)
            .putBoolean(KEY_CHRISTMAS_SNOW_OVERLAY, settings.christmasSnowOverlay)
            .putString(KEY_DEBUG_EASTER_EGG_OVERRIDE, settings.debugEasterEggOverride)
            .putInt(KEY_DEBUG_DATE_MONTH, settings.debugDateMonth)
            .putInt(KEY_DEBUG_DATE_DAY, settings.debugDateDay)
            .apply()

        settings.withPersistedRemoteControlCredential(persistedRemoteCredential)
    }

    fun ensureRemoteControlCredential(): AgentSettings = synchronized(REMOTE_CREDENTIAL_LOCK) {
        val settings = load()
        if (isUsableRemoteControlCredential(settings.remoteControlPin)) return@synchronized settings

        prefs.edit()
            .putString(KEY_REMOTE_PIN, generateRemoteControlCredential())
            .commit()
        load()
    }

    fun regenerateRemoteControlCredential(): AgentSettings = synchronized(REMOTE_CREDENTIAL_LOCK) {
        prefs.edit()
            .putString(KEY_REMOTE_PIN, generateRemoteControlCredential())
            .commit()
        load()
    }

    fun ensureRemoteControlCredential(): AgentSettings = synchronized(REMOTE_CREDENTIAL_LOCK) {
        val settings = load()
        if (settings.remoteControlPin.isNotBlank()) return@synchronized settings

        val securedSettings = settings.copy(remoteControlPin = generateRemoteControlCredential())
        save(securedSettings)
        securedSettings
    }

    fun regenerateRemoteControlCredential(): AgentSettings = synchronized(REMOTE_CREDENTIAL_LOCK) {
        load().copy(remoteControlPin = generateRemoteControlCredential()).also(::save)
    }

    fun syncLauncherIcon(settings: AgentSettings) {
        AppIconManager.syncForSettings(appContext, settings)
    }

    private companion object {
        const val REMOTE_CREDENTIAL_LENGTH = 32
        const val REMOTE_CREDENTIAL_ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
        val REMOTE_CREDENTIAL_LOCK = Any()
        val SECURE_RANDOM = SecureRandom()

        fun generateRemoteControlCredential(): String = buildString(REMOTE_CREDENTIAL_LENGTH) {
            repeat(REMOTE_CREDENTIAL_LENGTH) {
                append(REMOTE_CREDENTIAL_ALPHABET[SECURE_RANDOM.nextInt(REMOTE_CREDENTIAL_ALPHABET.length)])
            }
        }

        const val KEY_ONBOARDING = "has_completed_onboarding"
        const val KEY_BYPASS = "bypass_compatibility"
        const val KEY_ROOT_POWER = "root_power_mode"
        const val KEY_NERD_STATS = "show_nerd_stats"
        const val KEY_TYPING_HAPTICS = "typing_haptics_enabled"
        const val KEY_MINI_MODE = "mini_mode_overlay"
        const val KEY_BACKEND = "backend_mode"
        const val KEY_AICORE_PROFILE = "aicore_model_profile"
        const val KEY_LOCAL_URL = "local_endpoint_url"
        const val KEY_LOCAL_MODEL = "local_model_name"
        const val KEY_CLOUD_URL = "cloud_endpoint_url"
        const val KEY_CLOUD_KEY = "cloud_api_key"
        const val KEY_CLOUD_MODEL = "cloud_model_name"
        const val KEY_MCP_URLS = "mcp_server_urls"
        const val KEY_MULTI_AGENT = "multi_agent_enabled"
        const val KEY_CHECK_UPDATES_STARTUP = "check_updates_on_startup"
        const val KEY_AUTO_CHECK_PLUGIN_UPDATES = "auto_check_plugin_updates"
        const val KEY_LAST_PLUGIN_UPDATE_CHECK_MS = "last_plugin_update_check_ms"
        const val KEY_IGNORED_UPDATE_VER = "ignored_update_version"
        const val KEY_REMOTE_ENABLED = "remote_control_enabled"
        const val KEY_REMOTE_PORT = "remote_control_port"
        const val KEY_REMOTE_PIN = "remote_control_pin"
        const val KEY_APP_LANG = "app_language"
        const val KEY_LANG = "preferred_language"
        const val KEY_SUPPRESSED_EXTERNAL_WARNINGS = "suppressed_external_warnings"
        const val KEY_DISABLED_CONNECTIONS = "disabled_connections"
        const val KEY_SHOW_DEBUG_SHORTCUT = "show_debug_shortcut"
        const val KEY_AUTO_DISMISS_EXT_WARNINGS = "auto_dismiss_external_warnings"
        const val KEY_APP_ICON_MODE = "app_icon_mode"
        const val KEY_ADAPT_IN_APP_ICON = "adapt_in_app_icon"
        const val KEY_CHRISTMAS_SNOW_OVERLAY = "christmas_snow_overlay"
        const val KEY_DEBUG_EASTER_EGG_OVERRIDE = "debug_easter_egg_override"
        const val KEY_DEBUG_DATE_MONTH = "debug_date_month"
        const val KEY_DEBUG_DATE_DAY = "debug_date_day"
    }
}

internal const val REMOTE_CONTROL_CREDENTIAL_MIN_LENGTH = 32

internal fun isUsableRemoteControlCredential(credential: String): Boolean =
    credential.length >= REMOTE_CONTROL_CREDENTIAL_MIN_LENGTH && credential.none { it.isWhitespace() }

internal fun AgentSettings.withPersistedRemoteControlCredential(credential: String): AgentSettings =
    copy(remoteControlPin = credential)
