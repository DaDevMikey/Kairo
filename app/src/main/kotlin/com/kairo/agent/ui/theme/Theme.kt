/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.kairo.agent.ui.theme

import android.content.Context
import android.os.Build
import com.kairo.agent.data.KairoPlugin
import com.kairo.agent.data.PluginManager
import com.kairo.agent.ui.components.rememberPluginRevision
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

data class KairoPalette(
    val bg: Color = Color(0xFF0B0C0E),
    val surface: Color = Color(0xFF17191C),
    val pill: Color = Color(0xFF1E2025),
    val accent: Color = Color(0xFFA8C7FA),
    val cornerDp: Int = 24,
    val isCustomTheme: Boolean = false,
    val iconPack: String? = null
)

val LocalSesl9Enabled = staticCompositionLocalOf { false }
val LocalActiveThemePackage = staticCompositionLocalOf<String?> { null }

@Composable
private fun rememberActiveThemePlugin(): KairoPlugin? {
    val context = LocalContext.current.applicationContext
    val revision = rememberPluginRevision()
    return remember(context, revision) {
        PluginManager.getActiveThemePlugin(context)
    }
}

val LocalKairoPalette = staticCompositionLocalOf { KairoPalette() }

private val DarkColorScheme = darkColorScheme(
    primary = primaryDark,
    primaryContainer = primaryContainerDark,
    secondary = secondaryDark,
    tertiary = tertiaryDark
)

private val LightColorScheme = lightColorScheme(
    primary = primaryLight,
    primaryContainer = primaryContainerLight,
    secondary = secondaryLight,
    tertiary = tertiaryLight
)

@Composable
fun GemmATheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false,
    overrideThemePlugin: com.kairo.agent.data.KairoPlugin? = null,
    useActivePlugin: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    var iconPrefsTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.DisposableEffect(context) {
        val prefs = context.applicationContext.getSharedPreferences("kairo_settings", android.content.Context.MODE_PRIVATE)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "app_icon_mode" ||
                key == "adapt_in_app_icon" ||
                key == "app_language" ||
                key == "christmas_snow_overlay" ||
                key == "debug_easter_egg_override" ||
                key == "debug_date_month" ||
                key == "debug_date_day"
            ) {
                iconPrefsTick++
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val iconSettings = remember(context, iconPrefsTick) {
        com.kairo.agent.data.AgentSettingsStore(context).load()
    }
    val discoveredPlugin = rememberActiveThemePlugin()
    val activePlugin = when {
        !useActivePlugin -> null
        overrideThemePlugin != null -> overrideThemePlugin
        else -> discoveredPlugin
    }
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val seslEnabled = activePlugin?.usesSesl9Controls == true
    val colorScheme = if (activePlugin != null) {
        baseScheme.copy(
            primary = activePlugin.accentColorInt()?.let { androidx.compose.ui.graphics.Color(it) } ?: baseScheme.primary,
            background = activePlugin.bgColorInt()?.let { androidx.compose.ui.graphics.Color(it) } ?: baseScheme.background,
            surface = activePlugin.surfaceColorInt()?.let { androidx.compose.ui.graphics.Color(it) } ?: baseScheme.surface
        )
    } else {
        baseScheme
    }
    val resolvedScheme = if (seslEnabled) colorScheme.copy(
        onPrimary = Color.White,
        primaryContainer = colorScheme.primary.copy(alpha = 0.18f),
        onPrimaryContainer = Color(0xFFB5D4FF),
        secondaryContainer = Color(0xFF303033),
        onSecondaryContainer = Color(0xFFFFFFFF),
        surfaceContainer = colorScheme.surface,
        surfaceContainerLow = Color(0xFF101012),
        surfaceContainerHigh = Color(0xFF303033),
        onSurface = Color(0xFFFFFFFF),
        onSurfaceVariant = Color(0xFFA3A3A7),
        outline = Color(0xFF53535B),
        outlineVariant = Color(0xFF3A3A3D)
    ) else colorScheme

    val palette = if (activePlugin != null) {
        KairoPalette(
            bg = activePlugin.bgColorInt()?.let { Color(it) } ?: Color(0xFF010102),
            surface = activePlugin.surfaceColorInt()?.let { Color(it) } ?: Color(0xFF17171A),
            pill = activePlugin.surfaceColorInt()?.let { Color(it) } ?: Color(0xFF17171A),
            accent = activePlugin.accentColorInt()?.let { Color(it) } ?: Color(0xFF387AFF),
            cornerDp = activePlugin.cornerDp ?: 26,
            isCustomTheme = true,
            iconPack = activePlugin.iconPack
        )
    } else {
        KairoPalette()
    }

    val effectiveIconVariant = remember(
        iconSettings.adaptInAppIcon,
        iconSettings.appIconMode,
        iconSettings.appLanguage,
        iconSettings.debugDateMonth,
        iconSettings.debugDateDay
    ) {
        if (!iconSettings.adaptInAppIcon) {
            null
        } else {
            val resolved = com.kairo.agent.data.AppIconManager.currentEffectiveVariant(iconSettings)
            if (resolved == com.kairo.agent.data.AppIconMode.DEFAULT || resolved == com.kairo.agent.data.AppIconMode.AUTO) null else resolved
        }
    }
    val adaptedIconColors = remember(effectiveIconVariant, resolvedScheme.primary, resolvedScheme.tertiary) {
        effectiveIconVariant?.let { variant ->
            com.kairo.agent.data.AppIconManager.sparkleColorsFor(
                variant = variant,
                dynamicPrimary = resolvedScheme.primary,
                dynamicSecondary = resolvedScheme.tertiary
            )
        }
    }

    val activeEasterEgg = remember(
        iconSettings.appLanguage,
        iconSettings.christmasSnowOverlay,
        iconSettings.debugEasterEggOverride,
        iconSettings.debugDateMonth,
        iconSettings.debugDateDay
    ) {
        com.kairo.agent.data.AppIconManager.currentEasterEgg(iconSettings)
    }

    CompositionLocalProvider(
        LocalKairoPalette provides palette,
        LocalSesl9Enabled provides seslEnabled,
        LocalActiveThemePackage provides activePlugin?.packageName,
        com.kairo.agent.ui.components.LocalActiveAppIconColors provides adaptedIconColors,
        com.kairo.agent.ui.components.LocalActiveAppIconVariant provides effectiveIconVariant,
        com.kairo.agent.ui.components.LocalActiveIconEasterEgg provides activeEasterEgg
    ) {
        MaterialTheme(
            colorScheme = resolvedScheme,
            typography = if (seslEnabled) OneUiTypography else Typography,
            shapes = if (seslEnabled) OneUiShapes else androidx.compose.material3.Shapes(),
            content = content
        )
    }
}

