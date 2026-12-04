package com.kairo.agent.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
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
    val uiEngine: String? = null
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

/**
 * Discovers standalone Kairo plugin APKs via PackageManager intent queries
 * (`com.kairo.agent.PLUGIN`) without requiring plugins to be launchable.
 */
object PluginManager {
    const val ACTION_KAIRO_PLUGIN = "com.kairo.agent.PLUGIN"
    internal const val PREFS = "kairo_plugins"
    private const val KEY_ENABLED_THEME = "enabled_theme_pkg"
    private const val KEY_ENABLED_LANG_PREFIX = "enabled_lang_"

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
            buildPlugin(pm, svc.packageName, svc.loadLabel(pm).toString(), meta, hostSha256)
        }
        val fromActivities = activities.mapNotNull { info ->
            val act = info.activityInfo ?: return@mapNotNull null
            val meta = act.metaData ?: return@mapNotNull null
            buildPlugin(pm, act.packageName, act.loadLabel(pm).toString(), meta, hostSha256)
        }
        return (fromServices + fromActivities).distinctBy { it.packageName }
    }

    private fun buildPlugin(
        pm: PackageManager,
        packageName: String,
        fallbackLabel: String,
        meta: Bundle,
        hostSha256: String?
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
            toolName = meta.getString("kairo.plugin.tool_name"),
            toolDesc = meta.getString("kairo.plugin.tool_desc"),
            uiEngine = meta.getString("kairo.plugin.ui_engine")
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
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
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
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean("$KEY_ENABLED_LANG_PREFIX${plugin.packageName}", enabled)
                .apply()
        }
    }

    fun getActiveThemePlugin(context: Context): KairoPlugin? {
        val pkg = getEnabledThemePackage(context) ?: return null
        return discoverPlugins(context).firstOrNull { it.packageName == pkg && it.category == PluginCategory.THEME }
    }
}
