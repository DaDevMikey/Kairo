package com.kairo.agent.data

import android.content.Context
import android.content.Intent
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
        val pluginSha = getPackageSigningSha256(pm, packageName)
        val isOfficial = hostSha256 != null && pluginSha != null && hostSha256.equals(pluginSha, ignoreCase = true)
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

    fun getPackageSigningSha256(pm: PackageManager, packageName: String): String? = runCatching {
        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            }
            val signingInfo = pkgInfo.signingInfo ?: return@runCatching null
            val signers = if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
            signers?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            val pkgInfo = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            pkgInfo.signatures?.firstOrNull()?.toByteArray()
        } ?: return@runCatching null
        val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
        digest.joinToString(":") { "%02X".format(it) }
    }.getOrNull()

    fun getEnabledThemePackage(context: Context): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ENABLED_THEME, null)

    fun setEnabledThemePackage(context: Context, packageName: String?) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_ENABLED_THEME, packageName)
            .apply()
        com.kairo.agent.widget.refreshKairoWidgets(context)
    }

    fun isPluginEnabled(context: Context, plugin: KairoPlugin): Boolean =
        if (plugin.category == PluginCategory.THEME) getEnabledThemePackage(context) == plugin.packageName
        else context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean("$KEY_ENABLED_LANG_PREFIX${plugin.packageName}", false)

    fun setPluginEnabled(context: Context, plugin: KairoPlugin, enabled: Boolean) {
        if (plugin.category == PluginCategory.THEME) {
            setEnabledThemePackage(context, if (enabled) plugin.packageName else null)
        } else {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("$KEY_ENABLED_LANG_PREFIX${plugin.packageName}", enabled)
                .apply()
        }
    }

    fun isPluginScopeGranted(context: Context, packageName: String, scope: PluginScope): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean("$KEY_SCOPE_PREFIX${packageName}_${scope.key}", false)

    fun setPluginScopeGranted(context: Context, packageName: String, scope: PluginScope, granted: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("$KEY_SCOPE_PREFIX${packageName}_${scope.key}", granted)
            .apply()
    }

    fun getGrantedScopes(context: Context, plugin: KairoPlugin): Set<PluginScope> =
        plugin.requestedScopes.filter { isPluginScopeGranted(context, plugin.packageName, it) }.toSet()

    fun getMissingScopes(context: Context, plugin: KairoPlugin): Set<PluginScope> =
        plugin.requestedScopes - getGrantedScopes(context, plugin)

    fun getEnabledAddonTools(context: Context): List<Pair<KairoPlugin, PluginToolSpec>> =
        discoverPlugins(context)
            .filter { it.category == PluginCategory.ADDON && isPluginEnabled(context, it) }
            .flatMap { plugin -> plugin.tools.map { spec -> plugin to spec } }

    fun getActiveThemePlugin(context: Context): KairoPlugin? {
        val pkg = getEnabledThemePackage(context) ?: return null
        return discoverPlugins(context).firstOrNull { it.packageName == pkg && it.category == PluginCategory.THEME }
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
