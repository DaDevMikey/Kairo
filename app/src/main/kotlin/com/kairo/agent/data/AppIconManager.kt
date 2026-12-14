package com.kairo.agent.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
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

    fun syncForSettings(context: Context, settings: AgentSettings) {
        val cal = Calendar.getInstance()
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val effective = resolveEffectiveVariant(
            mode = settings.appIconMode,
            month = month,
            dayOfMonth = day,
            appLanguage = settings.appLanguage,
            deviceLanguage = Locale.getDefault().language
        )
        val targetAlias = effective.aliasClassName ?: AppIconMode.DEFAULT.aliasClassName!!
        val pm = context.applicationContext.packageManager
        val pkg = context.applicationContext.packageName

        for (alias in selectableAliases) {
            val comp = ComponentName(pkg, alias)
            val desiredState = if (alias == targetAlias) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            val currentState = runCatching { pm.getComponentEnabledSetting(comp) }.getOrNull()
            if (currentState != desiredState) {
                runCatching {
                    pm.setComponentEnabledSetting(comp, desiredState, PackageManager.DONT_KILL_APP)
                }
            }
        }
    }
}
