package com.kairo.agent.data

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import org.json.JSONArray
import java.security.MessageDigest

enum class PluginCategory(val key: String) {
    THEME("theme"),
    LANGUAGE_PACK("language"),
    ADDON("addon");

    companion object {
        fun fromType(rawType: String): PluginCategory = when (rawType.trim().lowercase()) {
            "theme" -> THEME
            "language", "language_pack", "lang" -> LANGUAGE_PACK
            "addon", "tool", "feature" -> ADDON
            else -> ADDON
        }
    }
}

enum class PluginScope(val key: String, val label: String) {
    READ_DEVICE("read_device", "Device Status & Context"),
    INTERNET("internet", "Outbound Internet Requests"),
    FILES("files", "Shared Storage & Media"),
    OVERLAY("overlay", "Floating Overlay Display"),
    UI_ACTIONS("ui_actions", "Open External Screens & Intents");

    companion object {
        fun fromKey(raw: String): PluginScope? =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) }
    }
}

data class PluginToolSpec(
    val name: String,
    val description: String,
    val argsSchemaHint: String = "{}",
    val scopes: Set<PluginScope> = emptySet(),
    val confirmationKind: String? = null
)

data class KairoPlugin(
    val packageName: String,
    val name: String,
    val description: String,
    val type: String, // "theme", "language", "addon" (legacy "tool" supported)
    val versionName: String = "1.0.0",
    val versionCode: Long = 1L,
    val signingSha256: String? = null,
    val firstInstallTime: Long = 0L,
    val isOfficialSigned: Boolean = false,
    val isOpenSource: Boolean = false,
    val sourceUrl: String? = null,
    val updateUrl: String? = null,
    val accentColorHex: String? = null,
    val bgColorHex: String? = null,
    val surfaceColorHex: String? = null,
    val langCode: String? = null,
    val iconPack: String? = null,
    val cornerDp: Int? = null,
    val toolName: String? = null,
    val toolDesc: String? = null,
    val tools: List<PluginToolSpec> = emptyList(),
    val requestedScopes: Set<PluginScope> = emptySet(),
    val serviceClassName: String? = null,
    val uiEngine: String? = null,
    val configActivityClassName: String? = null,
    val supportsInlineSettings: Boolean = false
) {
    val category: PluginCategory
        get() = PluginCategory.fromType(type)

    // A palette or icon-pack hint alone must never opt another theme into SESL controls.
    val usesSesl9Controls: Boolean
        get() = packageName == "com.kairo.plugin.oneui" && category == PluginCategory.THEME && uiEngine == "sesl9"

    /**
     * Non-open-source feature addons and themes (signed or unsigned by third parties)
     * trigger a security warning before enabling. Language packs do not.
     */
    val requiresNonOpenSourceWarning: Boolean
        get() = category != PluginCategory.LANGUAGE_PACK && !isOfficialSigned && !isOpenSource

    fun accentColorInt(): Int? = accentColorHex?.let { runCatching { Color.parseColor(it) }.getOrNull() }
    fun bgColorInt(): Int? = bgColorHex?.let { runCatching { Color.parseColor(it) }.getOrNull() }
    fun surfaceColorInt(): Int? = surfaceColorHex?.let { runCatching { Color.parseColor(it) }.getOrNull() }
}

internal fun parsePluginScopes(raw: String?): Set<PluginScope> {
    if (raw.isNullOrBlank()) return emptySet()
    return raw.split(',', ';', ' ')
        .mapNotNull { PluginScope.fromKey(it) }
        .toSet()
}

internal fun parsePluginToolsJson(
    toolsJson: String?,
    legacyToolName: String? = null,
    legacyToolDesc: String? = null
): List<PluginToolSpec> {
    val parsed = buildList {
        if (!toolsJson.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(toolsJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val n = normalizePluginToolName(obj.optString("name"))
                    if (n.isBlank()) continue
                    val kindHint = obj.optString("kind")
                        .ifBlank { obj.optString("confirmation") }
                        .trim()
                        .lowercase()
                        .takeIf { it.isNotBlank() }
                    val toolScopes = parsePluginScopes(
                        obj.optString("scopes").ifBlank { obj.optString("scope") }
                    )
                    add(
                        PluginToolSpec(
                            name = n,
                            description = obj.optString("desc").ifBlank { obj.optString("description") }
                                .ifBlank { "Plugin tool `$n`" },
                            argsSchemaHint = obj.optString("args").ifBlank { "{}" },
                            scopes = toolScopes,
                            confirmationKind = kindHint
                        )
                    )
                }
            }
        }
    }
    if (parsed.isNotEmpty()) return parsed.distinctBy { it.name }
    val legacy = normalizePluginToolName(legacyToolName.orEmpty())
    return if (legacy.isNotBlank()) {
        listOf(
            PluginToolSpec(
                name = legacy,
                description = legacyToolDesc?.takeIf { it.isNotBlank() } ?: "Plugin tool `$legacy`"
            )
        )
    } else {
        emptyList()
    }
}

internal fun normalizePluginToolName(raw: String): String =
    raw.trim()
        .lowercase()
        .replace(Regex("""[^a-z0-9_]+"""), "_")
        .trim('_')

internal fun resolvePluginActivityClassName(packageName: String, rawActivity: String?): String? {
    val trimmed = rawActivity?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return when {
        trimmed.startsWith(".") -> "$packageName$trimmed"
        trimmed.contains('.') -> trimmed
        else -> "$packageName.$trimmed"
    }
}

/**
 * Discovers standalone Kairo plugin APKs via PackageManager intent queries
 * (`com.kairo.agent.PLUGIN`) without requiring plugins to be launchable,
 * parses declared tools/permissions, and enforces per-plugin scope grants.
 */
object PluginManager {
    const val ACTION_KAIRO_PLUGIN = "com.kairo.agent.PLUGIN"
    internal const val PREFS = "kairo_plugins"
    private const val KEY_ENABLED_THEME = "enabled_theme_pkg"
    private const val KEY_ENABLED_LANG_PREFIX = "enabled_lang_"
    private const val KEY_SCOPE_PREFIX = "scope_"
    private const val KEY_AUTHORIZED_SIGNER_PREFIX = "authorized_signer_"
    private const val KEY_AUTHORIZED_INSTALL_PREFIX = "authorized_install_"

    private data class PluginAuthorizationIdentity(
        val signingSha256: String,
        val firstInstallTime: Long
    )

    val OFFICIAL_PLUGIN_PACKAGES: Set<String> = setOf(
        "com.kairo.plugin.oneui",
        "com.kairo.plugin.zh",
        "com.kairo.plugin.lang.zh",
        "com.damanmikey.kairo.powerpack"
    )

    val OFFICIAL_RELEASE_SIGNING_SHA256S: Set<String> = setOf(
        "2FDFFE72C34EC9A3D5AFE466C488C80523ABBE69166FFA9456BDD348DFA07968"
    )

    private fun normalizeSha256(raw: String?): String =
        raw.orEmpty().replace(":", "").trim().uppercase()

    internal fun isOfficialPluginSignature(
        packageName: String,
        pluginSha256: String?,
        hostSha256: String?
    ): Boolean {
        val normPlugin = normalizeSha256(pluginSha256)
        if (normPlugin.isEmpty()) return false
        val normHost = normalizeSha256(hostSha256)
        if (normHost.isNotEmpty() && normHost == normPlugin) return true
        return packageName in OFFICIAL_PLUGIN_PACKAGES && normPlugin in OFFICIAL_RELEASE_SIGNING_SHA256S
    }

    private val KNOWN_OPEN_SOURCE_HOSTS = listOf(
        "https://github.com/",
        "https://gitlab.com/",
        "https://codeberg.org/",
        "https://git.sr.ht/"
    )

    fun discoverPlugins(context: Context): List<KairoPlugin> {
        val pm = context.packageManager
        val intent = Intent(ACTION_KAIRO_PLUGIN)
        val hostSha256 = getPackageSigningSha256(pm, context.packageName)

        val services = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentServices(intent, PackageManager.GET_META_DATA)
        }
        val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, PackageManager.GET_META_DATA)
        }

        val fromServices = services.mapNotNull { info ->
            val svc = info.serviceInfo ?: return@mapNotNull null
            val meta = svc.metaData ?: return@mapNotNull null
            buildPlugin(
                pm = pm,
                packageName = svc.packageName,
                fallbackLabel = svc.loadLabel(pm).toString(),
                meta = meta,
                hostSha256 = hostSha256,
                serviceClassName = if (svc.exported) svc.name else null
            )
        }
        val fromActivities = activities.mapNotNull { info ->
            val act = info.activityInfo ?: return@mapNotNull null
            val meta = act.metaData ?: return@mapNotNull null
            buildPlugin(
                pm = pm,
                packageName = act.packageName,
                fallbackLabel = act.loadLabel(pm).toString(),
                meta = meta,
                hostSha256 = hostSha256,
                serviceClassName = null,
                fallbackConfigActivityClassName = if (act.exported) act.name else null
            )
        }
        return (fromServices + fromActivities).distinctBy { it.packageName }
    }

    private fun buildPlugin(
        pm: PackageManager,
        packageName: String,
        fallbackLabel: String,
        meta: Bundle,
        hostSha256: String?,
        serviceClassName: String?,
        fallbackConfigActivityClassName: String? = null
    ): KairoPlugin? {
        val type = meta.getString("kairo.plugin.type") ?: return null
        val category = PluginCategory.fromType(type)
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
        }.getOrNull()
        val versionName = pkgInfo?.versionName?.takeIf { it.isNotBlank() } ?: "1.0.0"
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo?.longVersionCode ?: 1L
        } else {
            @Suppress("DEPRECATION")
            (pkgInfo?.versionCode?.toLong() ?: 1L)
        }
        val pluginIdentity = getPackageAuthorizationIdentity(pm, packageName)
        val pluginSha = pluginIdentity?.signingSha256
        val isOfficial = isOfficialPluginSignature(packageName, pluginSha, hostSha256)
        val sourceUrl = meta.getString("kairo.plugin.source_url")?.trim()?.takeIf { it.isNotEmpty() }
        val declaredOpenSource = meta.getBoolean("kairo.plugin.open_source", false) ||
            (sourceUrl != null && KNOWN_OPEN_SOURCE_HOSTS.any { sourceUrl.startsWith(it, ignoreCase = true) })

        val legacyToolName = meta.getString("kairo.plugin.tool_name")
        val legacyToolDesc = meta.getString("kairo.plugin.tool_desc")
        val parsedTools = parsePluginToolsJson(
            toolsJson = meta.getString("kairo.plugin.tools_json"),
            legacyToolName = legacyToolName,
            legacyToolDesc = legacyToolDesc
        )
        val requestedScopes = parsePluginScopes(meta.getString("kairo.plugin.permissions"))

        return KairoPlugin(
            packageName = packageName,
            name = meta.getString("kairo.plugin.name") ?: fallbackLabel,
            description = meta.getString("kairo.plugin.description") ?: "Kairo ${category.key} extension",
            type = type,
            versionName = versionName,
            versionCode = versionCode,
            signingSha256 = pluginSha,
            firstInstallTime = pluginIdentity?.firstInstallTime ?: 0L,
            isOfficialSigned = isOfficial,
            isOpenSource = declaredOpenSource,
            sourceUrl = sourceUrl,
            updateUrl = meta.getString("kairo.plugin.update_url")?.trim()?.takeIf { it.isNotEmpty() },
            accentColorHex = meta.getString("kairo.plugin.accent_color"),
            bgColorHex = meta.getString("kairo.plugin.bg_color"),
            surfaceColorHex = meta.getString("kairo.plugin.surface_color"),
            langCode = meta.getString("kairo.plugin.lang_code"),
            iconPack = meta.getString("kairo.plugin.icon_pack"),
            cornerDp = meta.getInt("kairo.plugin.corner_dp", 0).takeIf { it > 0 },
            toolName = legacyToolName,
            toolDesc = legacyToolDesc,
            tools = parsedTools,
            requestedScopes = requestedScopes,
            serviceClassName = serviceClassName,
            uiEngine = meta.getString("kairo.plugin.ui_engine"),
            configActivityClassName = resolvePluginActivityClassName(
                packageName = packageName,
                rawActivity = meta.getString("kairo.plugin.config_activity")
            ) ?: fallbackConfigActivityClassName,
            supportsInlineSettings = meta.getString("kairo.plugin.settings_json") != null ||
                (serviceClassName != null && category == PluginCategory.ADDON)
        )
    }

    private fun getPackageAuthorizationIdentity(
        pm: PackageManager,
        packageName: String
    ): PluginAuthorizationIdentity? = runCatching {
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(
                packageName,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    PackageManager.GET_SIGNING_CERTIFICATES
                } else {
                    PackageManager.GET_SIGNATURES
                }
            )
        }
        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo ?: return@runCatching null
            val signers = if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
            signers?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures?.firstOrNull()?.toByteArray()
        } ?: return@runCatching null
        val firstInstallTime = pkgInfo.firstInstallTime.takeIf { it > 0L } ?: return@runCatching null
        val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
        PluginAuthorizationIdentity(
            signingSha256 = digest.joinToString(":") { "%02X".format(it) },
            firstInstallTime = firstInstallTime
        )
    }.getOrNull()

    fun getPackageSigningSha256(pm: PackageManager, packageName: String): String? =
        getPackageAuthorizationIdentity(pm, packageName)?.signingSha256

    private fun getStoredEnabledThemePackage(context: Context): String? =
        pluginPreferences(context).getString(KEY_ENABLED_THEME, null)

    fun getEnabledThemePackage(context: Context): String? =
        getActiveThemePlugin(context)?.packageName

    fun setEnabledThemePackage(context: Context, packageName: String?) {
        if (packageName == null) {
            pluginPreferences(context).edit().remove(KEY_ENABLED_THEME).apply()
            com.kairo.agent.widget.refreshKairoWidgets(context)
            return
        }
        val plugin = discoverPlugins(context).firstOrNull {
            it.packageName == packageName && it.category == PluginCategory.THEME
        }
        if (plugin == null) {
            pluginPreferences(context).edit().remove(KEY_ENABLED_THEME).apply()
            com.kairo.agent.widget.refreshKairoWidgets(context)
            return
        }
        setPluginEnabled(context, plugin, true)
    }

    fun isPluginEnabled(context: Context, plugin: KairoPlugin): Boolean {
        if (!hasCurrentAuthorizationIdentity(context, plugin)) return false
        val prefs = pluginPreferences(context)
        return if (plugin.category == PluginCategory.THEME) {
            prefs.getString(KEY_ENABLED_THEME, null) == plugin.packageName
        } else {
            prefs.getBoolean(enabledPluginKey(plugin.packageName), false)
        }
    }

    fun setPluginEnabled(context: Context, plugin: KairoPlugin, enabled: Boolean) {
        if (!enabled) {
            val editor = pluginPreferences(context).edit()
            if (plugin.category == PluginCategory.THEME) {
                if (getStoredEnabledThemePackage(context) == plugin.packageName) editor.remove(KEY_ENABLED_THEME)
            } else {
                editor.remove(enabledPluginKey(plugin.packageName))
            }
            editor.apply()
            if (plugin.category == PluginCategory.THEME) com.kairo.agent.widget.refreshKairoWidgets(context)
            return
        }

        val prefs = bindCurrentAuthorizationIdentity(context, plugin) ?: return
        if (plugin.category == PluginCategory.THEME) {
            prefs.edit().putString(KEY_ENABLED_THEME, plugin.packageName).apply()
            com.kairo.agent.widget.refreshKairoWidgets(context)
        } else {
            prefs.edit()
                .putBoolean(enabledPluginKey(plugin.packageName), true)
                .apply()
        }
    }

    fun isPluginScopeGranted(context: Context, plugin: KairoPlugin, scope: PluginScope): Boolean {
        if (!hasCurrentAuthorizationIdentity(context, plugin)) return false
        return pluginPreferences(context).getBoolean(scopeKey(plugin.packageName, scope), false)
    }

    fun setPluginScopeGranted(context: Context, plugin: KairoPlugin, scope: PluginScope, granted: Boolean) {
        if (!granted) {
            pluginPreferences(context).edit().remove(scopeKey(plugin.packageName, scope)).apply()
            return
        }
        val prefs = bindCurrentAuthorizationIdentity(context, plugin) ?: return
        prefs.edit().putBoolean(scopeKey(plugin.packageName, scope), true).apply()
    }

    fun getGrantedScopes(context: Context, plugin: KairoPlugin): Set<PluginScope> {
        if (!hasCurrentAuthorizationIdentity(context, plugin)) return emptySet()
        val prefs = pluginPreferences(context)
        return plugin.requestedScopes.filter { prefs.getBoolean(scopeKey(plugin.packageName, it), false) }.toSet()
    }

    fun getMissingScopes(context: Context, plugin: KairoPlugin): Set<PluginScope> =
        plugin.requestedScopes - getGrantedScopes(context, plugin)

    fun getEnabledAddonTools(context: Context): List<Pair<KairoPlugin, PluginToolSpec>> =
        discoverPlugins(context)
            .filter { it.category == PluginCategory.ADDON && isPluginEnabled(context, it) }
            .flatMap { plugin -> plugin.tools.map { spec -> plugin to spec } }

    fun getActiveThemePlugin(context: Context): KairoPlugin? {
        val pkg = getStoredEnabledThemePackage(context) ?: return null
        val plugin = discoverPlugins(context).firstOrNull {
            it.packageName == pkg && it.category == PluginCategory.THEME
        }
        if (plugin == null) {
            clearPluginAuthorization(context, pkg)
            return null
        }
        return plugin.takeIf { isPluginEnabled(context, it) }
    }

    /** Revokes enablement and scope grants after a package leaves its current install identity. */
    fun clearPluginAuthorization(context: Context, packageName: String) {
        val clearedActiveTheme = clearPluginAuthorization(pluginPreferences(context), packageName)
        if (clearedActiveTheme) com.kairo.agent.widget.refreshKairoWidgets(context)
    }

    private fun pluginPreferences(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun enabledPluginKey(packageName: String): String = "$KEY_ENABLED_LANG_PREFIX$packageName"

    private fun scopeKey(packageName: String, scope: PluginScope): String =
        "$KEY_SCOPE_PREFIX${packageName}_${scope.key}"

    private fun authorizedSignerKey(packageName: String): String = "$KEY_AUTHORIZED_SIGNER_PREFIX$packageName"

    private fun authorizedInstallKey(packageName: String): String = "$KEY_AUTHORIZED_INSTALL_PREFIX$packageName"

    private fun KairoPlugin.authorizationIdentity(): PluginAuthorizationIdentity? {
        val signer = signingSha256?.takeIf { it.isNotBlank() } ?: return null
        val installTime = firstInstallTime.takeIf { it > 0L } ?: return null
        return PluginAuthorizationIdentity(signer, installTime)
    }

    private fun readAuthorizedIdentity(
        prefs: SharedPreferences,
        packageName: String
    ): PluginAuthorizationIdentity? {
        val signer = prefs.getString(authorizedSignerKey(packageName), null) ?: return null
        val installTime = prefs.getLong(authorizedInstallKey(packageName), 0L).takeIf { it > 0L } ?: return null
        return PluginAuthorizationIdentity(signer, installTime)
    }

    private fun PluginAuthorizationIdentity.matches(other: PluginAuthorizationIdentity?): Boolean =
        other != null &&
            signingSha256.equals(other.signingSha256, ignoreCase = true) &&
            firstInstallTime == other.firstInstallTime

    private fun currentAuthorizationIdentity(context: Context, packageName: String): PluginAuthorizationIdentity? =
        getPackageAuthorizationIdentity(context.applicationContext.packageManager, packageName)

    private fun hasCurrentAuthorizationIdentity(context: Context, plugin: KairoPlugin): Boolean {
        val prefs = pluginPreferences(context)
        val current = currentAuthorizationIdentity(context, plugin.packageName)
        val snapshot = plugin.authorizationIdentity()
        val authorized = readAuthorizedIdentity(prefs, plugin.packageName)
        val matches = current?.matches(snapshot) == true && current.matches(authorized)
        if (!matches && hasAuthorizationState(prefs, plugin.packageName)) {
            val clearedActiveTheme = clearPluginAuthorization(prefs, plugin.packageName)
            if (clearedActiveTheme) com.kairo.agent.widget.refreshKairoWidgets(context)
        }
        return matches
    }

    private fun bindCurrentAuthorizationIdentity(context: Context, plugin: KairoPlugin): SharedPreferences? {
        val snapshot = plugin.authorizationIdentity() ?: return null
        val current = currentAuthorizationIdentity(context, plugin.packageName)
        if (!snapshot.matches(current)) {
            clearPluginAuthorization(context, plugin.packageName)
            return null
        }

        val prefs = pluginPreferences(context)
        val authorized = readAuthorizedIdentity(prefs, plugin.packageName)
        if (!current!!.matches(authorized)) {
            val clearedActiveTheme = clearPluginAuthorization(prefs, plugin.packageName)
            prefs.edit()
                .putString(authorizedSignerKey(plugin.packageName), current.signingSha256)
                .putLong(authorizedInstallKey(plugin.packageName), current.firstInstallTime)
                .apply()
            if (clearedActiveTheme) com.kairo.agent.widget.refreshKairoWidgets(context)
        }
        return prefs
    }

    private fun hasAuthorizationState(prefs: SharedPreferences, packageName: String): Boolean =
        prefs.getString(KEY_ENABLED_THEME, null) == packageName ||
            prefs.contains(enabledPluginKey(packageName)) ||
            prefs.contains(authorizedSignerKey(packageName)) ||
            prefs.contains(authorizedInstallKey(packageName)) ||
            PluginScope.entries.any { prefs.contains(scopeKey(packageName, it)) }

    private fun clearPluginAuthorization(prefs: SharedPreferences, packageName: String): Boolean {
        val clearedActiveTheme = prefs.getString(KEY_ENABLED_THEME, null) == packageName
        val editor = prefs.edit()
            .remove(enabledPluginKey(packageName))
            .remove(authorizedSignerKey(packageName))
            .remove(authorizedInstallKey(packageName))
        if (clearedActiveTheme) editor.remove(KEY_ENABLED_THEME)
        PluginScope.entries.forEach { editor.remove(scopeKey(packageName, it)) }
        editor.apply()
        return clearedActiveTheme
    }

    /**
     * Resolves an exported configure/settings Activity for [plugin] using `kairo.plugin.config_activity`
     * metadata first and falling back to [PackageManager.getLaunchIntentForPackage].
     */
    fun resolveConfigureIntent(context: Context, plugin: KairoPlugin): Intent? {
        val pm = context.packageManager
        val explicitClass = plugin.configActivityClassName
        if (!explicitClass.isNullOrBlank()) {
            val explicitIntent = Intent().apply {
                setClassName(plugin.packageName, explicitClass)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(explicitIntent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(explicitIntent, 0)
            }
            if (resolved?.activityInfo?.exported == true) {
                return explicitIntent
            }
        }
        return pm.getLaunchIntentForPackage(plugin.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun launchPluginConfigureActivity(context: Context, plugin: KairoPlugin): Boolean {
        val intent = resolveConfigureIntent(context, plugin) ?: return false
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
