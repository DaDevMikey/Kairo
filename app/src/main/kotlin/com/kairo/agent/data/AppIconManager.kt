package com.kairo.agent.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Color
import java.util.Calendar
import java.util.Locale

// Proudly made in the Netherlands 🇳🇱
enum class AppIconMode(val storageKey: String, val aliasClassName: String?) {
    AUTO("auto", null),
    DEFAULT("default", "com.kairo.agent.MainLauncherDefault"),
    MATERIAL_YOU("material_you", "com.kairo.agent.MainLauncherMaterialYou"),
    DUTCH_FLAG("dutch_flag", "com.kairo.agent.MainLauncherDutchFlag"),
    GOLD("gold", "com.kairo.agent.MainLauncherGold"),
    SINTERKLAAS("sinterklaas", "com.kairo.agent.MainLauncherSinterklaas"),
    CHRISTMAS("christmas", "com.kairo.agent.MainLauncherChristmas"),
    NEW_YEAR("new_year", "com.kairo.agent.MainLauncherNewYear"),
    HALLOWEEN("halloween", "com.kairo.agent.MainLauncherHalloween");

    companion object {
        fun fromStorageKey(raw: String?): AppIconMode =
            entries.firstOrNull { it.storageKey == raw } ?: AUTO
    }
}

enum class IconEasterEgg {
    NONE,
    KINGS_DAY_CONFETTI,
    SINTERKLAAS_TREATS,
    CHRISTMAS_SNOW,
    NEW_YEAR_FIREWORKS,
    HALLOWEEN_SPOOKY
}

/**
 * Manages Kairo launcher icon variants and seasonal auto-switching.
 * Proudly made in the Netherlands 🇳🇱.
 */
object AppIconManager {
    private val selectableAliases = AppIconMode.entries.mapNotNull { it.aliasClassName }

    fun resolveEffectiveVariant(
        mode: AppIconMode,
        month: Int,
        dayOfMonth: Int,
        appLanguage: String,
        deviceLanguage: String = Locale.getDefault().language
    ): AppIconMode {
        if (mode == AppIconMode.SINTERKLAAS) {
            val isDutch = appLanguage.startsWith("nl", ignoreCase = true) ||
                deviceLanguage.startsWith("nl", ignoreCase = true)
            return if (isDutch) AppIconMode.SINTERKLAAS else AppIconMode.DEFAULT
        }
        if (mode != AppIconMode.AUTO) return mode
        val isDutch = appLanguage.startsWith("nl", ignoreCase = true) ||
            deviceLanguage.startsWith("nl", ignoreCase = true)
        return when {
            isDutch && ((month == 11 && dayOfMonth >= 15) || (month == 12 && dayOfMonth <= 5)) ->
                AppIconMode.SINTERKLAAS
            month == 12 && dayOfMonth in 15..26 ->
                AppIconMode.CHRISTMAS
            (month == 12 && dayOfMonth == 31) || (month == 1 && dayOfMonth == 1) ->
                AppIconMode.NEW_YEAR
            month == 10 && dayOfMonth == 31 ->
                AppIconMode.HALLOWEEN
            else ->
                AppIconMode.DEFAULT
        }
    }

    fun currentEffectiveVariant(settings: AgentSettings): AppIconMode {
        val cal = Calendar.getInstance()
        val month = if (settings.debugDateMonth in 1..12) settings.debugDateMonth else cal.get(Calendar.MONTH) + 1
        val day = if (settings.debugDateDay in 1..31) settings.debugDateDay else cal.get(Calendar.DAY_OF_MONTH)
        return resolveEffectiveVariant(
            mode = settings.appIconMode,
            month = month,
            dayOfMonth = day,
            appLanguage = settings.appLanguage,
            deviceLanguage = Locale.getDefault().language
        )
    }

    fun resolveEasterEgg(
        month: Int,
        dayOfMonth: Int,
        appLanguage: String,
        deviceLanguage: String = Locale.getDefault().language,
        christmasSnowEnabled: Boolean = true
    ): IconEasterEgg {
        val isDutch = appLanguage.startsWith("nl", ignoreCase = true) ||
            deviceLanguage.startsWith("nl", ignoreCase = true)
        return when {
            month == 4 && dayOfMonth == 27 -> IconEasterEgg.KINGS_DAY_CONFETTI
            isDutch && month == 12 && dayOfMonth == 5 -> IconEasterEgg.SINTERKLAAS_TREATS
            month == 1 && dayOfMonth == 1 -> IconEasterEgg.NEW_YEAR_FIREWORKS
            month == 10 && dayOfMonth == 31 -> IconEasterEgg.HALLOWEEN_SPOOKY
            christmasSnowEnabled && (month == 12 || month == 1 || month == 2) -> IconEasterEgg.CHRISTMAS_SNOW
            else -> IconEasterEgg.NONE
        }
    }

    fun currentEasterEgg(settings: AgentSettings): IconEasterEgg {
        if (settings.debugEasterEggOverride.isNotBlank()) {
            if (settings.debugEasterEggOverride == "NONE") return IconEasterEgg.NONE
            IconEasterEgg.entries.firstOrNull { it.name == settings.debugEasterEggOverride }?.let { return it }
        }
        val cal = Calendar.getInstance()
        val month = if (settings.debugDateMonth in 1..12) settings.debugDateMonth else cal.get(Calendar.MONTH) + 1
        val day = if (settings.debugDateDay in 1..31) settings.debugDateDay else cal.get(Calendar.DAY_OF_MONTH)
        return resolveEasterEgg(
            month = month,
            dayOfMonth = day,
            appLanguage = settings.appLanguage,
            deviceLanguage = Locale.getDefault().language,
            christmasSnowEnabled = settings.christmasSnowOverlay
        )
    }

    fun sparkleColorsFor(
        variant: AppIconMode,
        dynamicPrimary: Color? = null,
        dynamicSecondary: Color? = null
    ): List<Color>? = when (variant) {
        AppIconMode.AUTO, AppIconMode.DEFAULT -> null
        AppIconMode.SINTERKLAAS -> listOf(Color(0xFFFFE082), Color(0xFFFF8F00), Color(0xFFC62828), Color(0xFFFFD54F))
        AppIconMode.CHRISTMAS -> listOf(Color(0xFFFFFDE7), Color(0xFF81C784), Color(0xFFEF5350), Color(0xFFFFD54F))
        AppIconMode.NEW_YEAR -> listOf(Color(0xFFFFF59D), Color(0xFF80D8FF), Color(0xFFFF80AB), Color(0xFFD4AF37))
        AppIconMode.HALLOWEEN -> listOf(Color(0xFFFFC107), Color(0xFFFF5722), Color(0xFF9C27B0), Color(0xFFFF9800))
        AppIconMode.DUTCH_FLAG -> listOf(Color(0xFFFF6B00), Color(0xFFFF9E00), Color(0xFFFFB74D), Color(0xFFFF7A00))
        AppIconMode.GOLD -> listOf(Color(0xFFFFF59D), Color(0xFFFFD54F), Color(0xFFD49B1A), Color(0xFFFFE082))
        AppIconMode.MATERIAL_YOU -> if (dynamicPrimary != null && dynamicSecondary != null) {
            listOf(dynamicPrimary, dynamicSecondary, dynamicPrimary.copy(alpha = 0.85f), dynamicSecondary)
        } else {
            listOf(Color(0xFFD2E3FC), Color(0xFF8AB4F8), Color(0xFFA8C7FA), Color(0xFF7FCFFF))
        }
    }

    fun syncForSettings(context: Context, settings: AgentSettings) {
        val effective = currentEffectiveVariant(settings)
        val targetAlias = effective.aliasClassName ?: AppIconMode.DEFAULT.aliasClassName!!
        val pm = context.applicationContext.packageManager
        val pkg = context.applicationContext.packageName

        // Enable the target alias BEFORE disabling others so the launcher never sees zero enabled aliases.
        val targetComp = ComponentName(pkg, targetAlias)
        if (runCatching { pm.getComponentEnabledSetting(targetComp) }.getOrNull() !=
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        ) {
            runCatching {
                pm.setComponentEnabledSetting(
                    targetComp,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }

        for (alias in selectableAliases) {
            if (alias == targetAlias) continue
            val comp = ComponentName(pkg, alias)
            val currentState = runCatching { pm.getComponentEnabledSetting(comp) }.getOrNull()
            if (currentState != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                runCatching {
                    pm.setComponentEnabledSetting(
                        comp,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
        }
    }
}
