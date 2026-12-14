package com.kairo.agent.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kairo.agent.data.AppIconMode
import kotlin.math.sin

/**
 * Multi-orb blurred aurora background that reacts live to Kairo's state
 * (idle breathing, voice listening amplitude, active generation) and active icon secrets.
 */
@Composable
fun ReactiveAuroraBackground(
    isGenerating: Boolean = false,
    isListening: Boolean = false,
    rmsDb: Float = 0f,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "reactive_aurora")
    val drift by transition.animateFloat(
        initialValue = -0.15f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isGenerating || isListening) 2600 else 5500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aurora_drift"
    )
    val secretPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aurora_secret_phase"
    )

    val voiceBoost by animateFloatAsState(
        targetValue = if (isListening) (1f + (rmsDb / 12f) * 0.45f) else if (isGenerating) 1.25f else 1f,
        animationSpec = spring(),
        label = "voice_boost"
    )

    val palette = com.kairo.agent.ui.theme.LocalKairoPalette.current
    val iconVariant = LocalActiveAppIconVariant.current
    val activeAlpha = if (isListening || isGenerating) 0.56f else 0.42f

    val targetOrb1 = when (iconVariant) {
        AppIconMode.DUTCH_FLAG -> Color(0xFFAE1C28).copy(alpha = activeAlpha) // Dutch Red
        AppIconMode.SINTERKLAAS -> Color(0xFFB71C1C).copy(alpha = activeAlpha) // Velvet Crimson
        AppIconMode.CHRISTMAS -> Color(0xFF1B5E20).copy(alpha = activeAlpha) // Evergreen Pine
        AppIconMode.NEW_YEAR -> Color(0xFF283593).copy(alpha = activeAlpha) // Midnight Indigo
        AppIconMode.HALLOWEEN -> Color(0xFF6A1B9A).copy(alpha = activeAlpha) // Twilight Purple
        AppIconMode.GOLD -> Color(0xFF8D6E63).copy(alpha = activeAlpha) // Warm Bronze
        AppIconMode.MATERIAL_YOU -> MaterialTheme.colorScheme.primary.copy(alpha = activeAlpha)
        else -> when {
            palette.isCustomTheme -> palette.accent.copy(alpha = if (isListening || isGenerating) 0.55f else 0.36f)
            isListening -> Color(0xFF1A56DB).copy(alpha = 0.48f)
            isGenerating -> Color(0xFF6D28D9).copy(alpha = 0.44f)
            else -> Color(0xFF0E2356).copy(alpha = 0.55f)
        }
    }

    val targetOrb2 = when (iconVariant) {
        AppIconMode.DUTCH_FLAG -> Color(0xFF21468B).copy(alpha = activeAlpha) // Dutch Royal Blue
        AppIconMode.SINTERKLAAS -> Color(0xFFFFB300).copy(alpha = 0.34f) // Miter Gold
        AppIconMode.CHRISTMAS -> Color(0xFFC62828).copy(alpha = 0.34f) // Holly Red
        AppIconMode.NEW_YEAR -> Color(0xFFFFD54F).copy(alpha = 0.34f) // Champagne Gold
        AppIconMode.HALLOWEEN -> Color(0xFFFF6D00).copy(alpha = 0.36f) // Jack-o'-lantern Orange
        AppIconMode.GOLD -> Color(0xFFFFD54F).copy(alpha = 0.34f) // Metallic Gold
        AppIconMode.MATERIAL_YOU -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.34f)
        else -> when {
            palette.isCustomTheme -> palette.accent.copy(alpha = 0.22f)
            isListening -> Color(0xFF0EA5E9).copy(alpha = 0.34f)
            isGenerating -> Color(0xFFDB2777).copy(alpha = 0.30f)
            else -> Color(0xFF1E1B4B).copy(alpha = 0.35f)
        }
    }

    val targetOrb3 = when (iconVariant) {
        AppIconMode.DUTCH_FLAG -> Color(0xFFFFFFFF).copy(alpha = 0.24f) // Dutch White middle band
        AppIconMode.CHRISTMAS -> Color(0xFFE8F5E9).copy(alpha = 0.20f) // Snow glow
        AppIconMode.NEW_YEAR -> Color(0xFFFF80AB).copy(alpha = 0.24f) // Firework Magenta
        else -> Color.Transparent
    }

    val primaryOrbColor by animateColorAsState(targetValue = targetOrb1, animationSpec = tween(500), label = "orb1_color")
    val secondaryOrbColor by animateColorAsState(targetValue = targetOrb2, animationSpec = tween(500), label = "orb2_color")
    val tertiaryOrbColor by animateColorAsState(targetValue = targetOrb3, animationSpec = tween(500), label = "orb3_color")

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (palette.isCustomTheme) palette.bg else Color(0xFF000000))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .blur(90.dp)
        ) {
            val w = size.width
            val h = size.height

            val center1 = Offset(w * (0.5f + drift), h * 0.85f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primaryOrbColor, Color.Transparent),
                    center = center1,
                    radius = w * 0.85f * voiceBoost
                ),
                radius = w * 0.85f * voiceBoost,
                center = center1
            )

            val center2 = Offset(w * (0.3f - drift * 0.8f), h * 0.72f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(secondaryOrbColor, Color.Transparent),
                    center = center2,
                    radius = w * 0.65f * voiceBoost
                ),
                radius = w * 0.65f * voiceBoost,
                center = center2
            )

            if (tertiaryOrbColor.alpha > 0.01f) {
                val center3 = Offset(w * (0.68f + drift * 0.5f), h * 0.78f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(tertiaryOrbColor, Color.Transparent),
                        center = center3,
                        radius = w * 0.55f * voiceBoost
                    ),
                    radius = w * 0.55f * voiceBoost,
                    center = center3
                )
            }
        }

        // Subtle icon-specific secret floating particles
        val secretParticleColor = when (iconVariant) {
            AppIconMode.DUTCH_FLAG -> Color(0xFFFF8F00) // Royal Dutch Oranje sparks
            AppIconMode.SINTERKLAAS -> Color(0xFFFFD54F) // Golden strooigoed sparks
            AppIconMode.CHRISTMAS -> Color(0xFFFFFFFF) // Falling snowflakes
            AppIconMode.NEW_YEAR -> Color(0xFFFFF59D) // Firework twinkles
            AppIconMode.HALLOWEEN -> Color(0xFFFF9100) // Glowing embers
            AppIconMode.GOLD -> Color(0xFFFFE082) // Gold shimmer
            else -> null
        }
        if (secretParticleColor != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val fallsDown = iconVariant == AppIconMode.CHRISTMAS || iconVariant == AppIconMode.SINTERKLAAS
                for (i in 0 until 12) {
                    val seed = i * 0.6180339f
                    val baseX = ((seed * 1.7f) % 1f) * w
                    val rawY = if (fallsDown) {
                        ((secretPhase + seed) % 1f) * h
                    } else {
                        (1f - ((secretPhase + seed) % 1f)) * h
                    }
                    val swayX = sin((secretPhase * 6.283f + i).toDouble()).toFloat() * 14f
                    val twinkle = (0.14f + 0.22f * ((sin((secretPhase * 6.283f * 2f + i).toDouble()).toFloat() + 1f) * 0.5f))
                    drawCircle(
                        color = secretParticleColor.copy(alpha = twinkle),
                        radius = if (i % 3 == 0) 3.2f else 2.0f,
                        center = Offset((baseX + swayX).coerceIn(0f, w), rawY)
                    )
                }
            }
        }
    }
}
