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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.kairo.agent.data.AppIconMode
import com.kairo.agent.data.IconEasterEgg
import kotlin.math.cos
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
    val palette = com.kairo.agent.ui.theme.LocalKairoPalette.current
    val iconVariant = LocalActiveAppIconVariant.current
    val easterEgg = LocalActiveIconEasterEgg.current
    val needsSecretPhase = easterEgg != IconEasterEgg.NONE || when (iconVariant) {
        AppIconMode.DUTCH_FLAG, AppIconMode.SINTERKLAAS, AppIconMode.CHRISTMAS,
        AppIconMode.NEW_YEAR, AppIconMode.HALLOWEEN, AppIconMode.GOLD -> true
        else -> false
    }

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
    val secretPhase = if (needsSecretPhase) {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "aurora_secret_phase"
        ).value
    } else 0f

    val voiceBoost by animateFloatAsState(
        targetValue = if (isListening) (1f + (rmsDb / 12f) * 0.45f) else if (isGenerating) 1.25f else 1f,
        animationSpec = spring(),
        label = "voice_boost"
    )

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
        Canvas(modifier = Modifier.fillMaxSize()) {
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

        when (easterEgg) {
            IconEasterEgg.KINGS_DAY_CONFETTI -> {
                val confettiColors = listOf(
                    Color(0xFFFF6B00), // Royal Dutch Orange
                    Color(0xFFFF9E00), // Warm Oranje
                    Color(0xFFAE1C28), // Dutch Red
                    Color(0xFFFFFFFF), // White
                    Color(0xFF21468B), // Dutch Blue
                    Color(0xFFFFD54F)  // Gold
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    for (i in 0 until 28) {
                        val seed = i * 0.6180339f
                        val progress = (secretPhase * (1f + (i % 3) * 0.25f) + seed) % 1f
                        val baseX = ((seed * 2.3f) % 1f) * w
                        val sway = sin((secretPhase * 6.283f * 2f + i).toDouble()).toFloat() * 22f
                        val x = (baseX + sway).coerceIn(0f, w)
                        val y = progress * h
                        val angle = (secretPhase * 360f * (if (i % 2 == 0) 1 else -1) + i * 37f) % 360f
                        val color = confettiColors[i % confettiColors.size].copy(alpha = 0.72f)
                        rotate(degrees = angle, pivot = Offset(x, y)) {
                            drawRect(
                                color = color,
                                topLeft = Offset(x - 6f, y - 3f),
                                size = Size(12f, 6f)
                            )
                        }
                    }
                }
            }

            IconEasterEgg.SINTERKLAAS_TREATS -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    for (i in 0 until 22) {
                        val seed = i * 0.6180339f
                        val progress = (secretPhase * (0.85f + (i % 3) * 0.2f) + seed) % 1f
                        val baseX = ((seed * 2.1f) % 1f) * w
                        val sway = sin((secretPhase * 6.283f + i).toDouble()).toFloat() * 16f
                        val x = (baseX + sway).coerceIn(0f, w)
                        val y = progress * h
                        when (i % 4) {
                            0 -> {
                                // Wrapped pakje (mini gift)
                                val boxColor = if (i % 8 == 0) Color(0xFFD32F2F) else Color(0xFF1976D2)
                                val angle = (secretPhase * 180f + i * 29f) % 360f
                                rotate(degrees = angle, pivot = Offset(x, y)) {
                                    drawRect(
                                        color = boxColor.copy(alpha = 0.78f),
                                        topLeft = Offset(x - 7f, y - 7f),
                                        size = Size(14f, 14f)
                                    )
                                    drawRect(
                                        color = Color(0xFFFFD54F).copy(alpha = 0.9f),
                                        topLeft = Offset(x - 1.5f, y - 7f),
                                        size = Size(3f, 14f)
                                    )
                                    drawRect(
                                        color = Color(0xFFFFD54F).copy(alpha = 0.9f),
                                        topLeft = Offset(x - 7f, y - 1.5f),
                                        size = Size(14f, 3f)
                                    )
                                }
                            }
                            1 -> {
                                // Gold chocolate coin
                                drawCircle(
                                    color = Color(0xFFFFD54F).copy(alpha = 0.78f),
                                    radius = 6.5f,
                                    center = Offset(x, y)
                                )
                                drawCircle(
                                    color = Color(0xFFFF8F00).copy(alpha = 0.75f),
                                    radius = 4.2f,
                                    center = Offset(x, y),
                                    style = Stroke(width = 1.2f)
                                )
                            }
                            else -> {
                                // Pepernoot
                                drawCircle(
                                    color = Color(0xFF8D5524).copy(alpha = 0.78f),
                                    radius = 5.2f,
                                    center = Offset(x, y)
                                )
                                drawCircle(
                                    color = Color(0xFFB57845).copy(alpha = 0.55f),
                                    radius = 2.0f,
                                    center = Offset(x - 1.4f, y - 1.4f)
                                )
                            }
                        }
                    }
                }
            }

            IconEasterEgg.CHRISTMAS_SNOW -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    for (i in 0 until 34) {
                        val seed = i * 0.6180339f
                        val speed = 0.7f + (i % 4) * 0.25f
                        val progress = (secretPhase * speed + seed) % 1f
                        val baseX = ((seed * 2.7f) % 1f) * w
                        val sway = sin((secretPhase * 6.283f + i * 0.7f).toDouble()).toFloat() * (12f + (i % 3) * 6f)
                        val x = (baseX + sway).coerceIn(0f, w)
                        val y = progress * h
                        val radius = when (i % 4) {
                            0 -> 5.5f
                            1 -> 3.6f
                            else -> 2.3f
                        }
                        val alpha = if (i % 4 == 0) 0.42f else 0.68f
                        drawCircle(
                            color = Color.White.copy(alpha = alpha),
                            radius = radius,
                            center = Offset(x, y)
                        )
                    }
                }
            }

            IconEasterEgg.NEW_YEAR_FIREWORKS -> {
                val fireworkColors = listOf(
                    Color(0xFFFFD54F),
                    Color(0xFF80D8FF),
                    Color(0xFFFF80AB),
                    Color(0xFF69F0AE),
                    Color(0xFFFFFFFF)
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    for (burst in 0 until 4) {
                        val burstCycle = (secretPhase * 2f + burst * 0.25f) % 1f
                        val cx = w * (0.20f + ((burst * 0.23f) % 0.65f))
                        val cy = h * (0.16f + ((burst * 0.17f) % 0.34f))
                        val maxRadius = w * (0.16f + (burst % 2) * 0.06f)
                        val radius = burstCycle * maxRadius
                        val fade = (1f - burstCycle).coerceIn(0f, 1f)
                        val baseColor = fireworkColors[burst % fireworkColors.size]
                        val rays = 14
                        for (r in 0 until rays) {
                            val angle = (r.toDouble() / rays.toDouble()) * Math.PI * 2.0
                            val ex = cx + (cos(angle) * radius).toFloat()
                            val ey = cy + (sin(angle) * radius).toFloat() + burstCycle * burstCycle * 26f
                            val tx = cx + (cos(angle) * (radius * 0.65f)).toFloat()
                            val ty = cy + (sin(angle) * (radius * 0.65f)).toFloat() + burstCycle * burstCycle * 14f
                            drawLine(
                                color = baseColor.copy(alpha = fade * 0.65f),
                                start = Offset(tx, ty),
                                end = Offset(ex, ey),
                                strokeWidth = 2.5f
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = fade * 0.85f),
                                radius = 2.6f * fade + 1f,
                                center = Offset(ex, ey)
                            )
                        }
                    }
                }
            }

            else -> {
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
    }
}

/**
 * Spooky Halloween home-screen decoration (pumpkins, bats, and ghosts) shown before a chat is opened.
 */
@Composable
fun HalloweenHomeOverlay(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "halloween_home")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "halloween_phase"
    )
    val bob by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halloween_bob"
    )

    val batPath = remember { Path() }
    val ghostPath = remember { Path() }
    val leftEyePath = remember { Path() }
    val rightEyePath = remember { Path() }
    val mouthPath = remember { Path() }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // 1. Flying bats in upper sky
        for (b in 0 until 3) {
            val batProgress = (phase + b * 0.33f) % 1f
            val bx = batProgress * (w + 120f) - 60f
            val by = h * (0.14f + b * 0.08f) + sin((batProgress * 12.56f + b).toDouble()).toFloat() * 18f
            val flap = sin((phase * 38f + b * 2f).toDouble()).toFloat() * 12f
            batPath.reset()
            batPath.moveTo(bx, by)
            batPath.quadraticTo(bx - 16f, by - 14f + flap, bx - 30f, by + flap * 0.5f)
            batPath.quadraticTo(bx - 14f, by + 4f, bx, by + 5f)
            batPath.quadraticTo(bx + 14f, by + 4f, bx + 30f, by + flap * 0.5f)
            batPath.quadraticTo(bx + 16f, by - 14f + flap, bx, by)
            batPath.close()
            drawPath(batPath, color = Color(0xFF1A1026).copy(alpha = 0.72f))
        }

        // 2. Two floating friendly ghosts on left and right sides
        val ghostPositions = listOf(
            Offset(w * 0.16f, h * 0.34f + bob * 14f),
            Offset(w * 0.84f, h * 0.28f - bob * 12f)
        )
        ghostPositions.forEach { center ->
            val r = 24f
            ghostPath.reset()
            ghostPath.moveTo(center.x - r, center.y + r * 0.9f)
            ghostPath.lineTo(center.x - r, center.y - r * 0.2f)
            ghostPath.quadraticTo(center.x - r, center.y - r * 1.2f, center.x, center.y - r * 1.2f)
            ghostPath.quadraticTo(center.x + r, center.y - r * 1.2f, center.x + r, center.y - r * 0.2f)
            ghostPath.lineTo(center.x + r, center.y + r * 0.9f)
            ghostPath.quadraticTo(center.x + r * 0.5f, center.y + r * 0.55f, center.x, center.y + r * 0.9f)
            ghostPath.quadraticTo(center.x - r * 0.5f, center.y + r * 0.55f, center.x - r, center.y + r * 0.9f)
            ghostPath.close()
            drawPath(ghostPath, color = Color(0xFFF3E5F5).copy(alpha = 0.26f))
            drawCircle(color = Color(0xFF1A1026).copy(alpha = 0.55f), radius = 3.2f, center = Offset(center.x - 8f, center.y - 6f))
            drawCircle(color = Color(0xFF1A1026).copy(alpha = 0.55f), radius = 3.2f, center = Offset(center.x + 8f, center.y - 6f))
        }

        // 3. Two glowing Jack-o'-lantern pumpkins at bottom corners
        val pumpkinCenters = listOf(
            Offset(w * 0.16f, h * 0.86f),
            Offset(w * 0.84f, h * 0.86f)
        )
        val glowAlpha = 0.72f + 0.18f * bob
        pumpkinCenters.forEach { pc ->
            // Stem
            drawRect(
                color = Color(0xFF33691E).copy(alpha = 0.78f),
                topLeft = Offset(pc.x - 4f, pc.y - 32f),
                size = Size(8f, 12f)
            )
            // Pumpkin body
            drawOval(
                color = Color(0xFFE65100).copy(alpha = 0.72f),
                topLeft = Offset(pc.x - 30f, pc.y - 22f),
                size = Size(60f, 44f)
            )
            drawOval(
                color = Color(0xFFFF6D00).copy(alpha = 0.78f),
                topLeft = Offset(pc.x - 20f, pc.y - 22f),
                size = Size(40f, 44f)
            )
            // Glowing triangular eyes
            leftEyePath.reset()
            leftEyePath.moveTo(pc.x - 13f, pc.y - 3f)
            leftEyePath.lineTo(pc.x - 8f, pc.y - 12f)
            leftEyePath.lineTo(pc.x - 3f, pc.y - 3f)
            leftEyePath.close()
            rightEyePath.reset()
            rightEyePath.moveTo(pc.x + 3f, pc.y - 3f)
            rightEyePath.lineTo(pc.x + 8f, pc.y - 12f)
            rightEyePath.lineTo(pc.x + 13f, pc.y - 3f)
            rightEyePath.close()
            mouthPath.reset()
            mouthPath.moveTo(pc.x - 14f, pc.y + 6f)
            mouthPath.lineTo(pc.x - 6f, pc.y + 12f)
            mouthPath.lineTo(pc.x, pc.y + 7f)
            mouthPath.lineTo(pc.x + 6f, pc.y + 12f)
            mouthPath.lineTo(pc.x + 14f, pc.y + 6f)
            mouthPath.quadraticTo(pc.x, pc.y + 17f, pc.x - 14f, pc.y + 6f)
            mouthPath.close()
            val jackGlow = Color(0xFFFFEA00).copy(alpha = glowAlpha)
            drawPath(leftEyePath, color = jackGlow)
            drawPath(rightEyePath, color = jackGlow)
            drawPath(mouthPath, color = jackGlow)
        }
    }
}
