package com.kairo.agent.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.flow.map

data class FoldablePostureState(
    val isFlexSplit: Boolean = false,
    val bottomPaneHeightDp: Dp = 0.dp,
    val hingeThicknessDp: Dp = 0.dp,
    val isCompactCoverScreen: Boolean = false
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun isCompactCoverDimensions(screenWidthDp: Int, screenHeightDp: Int): Boolean =
    screenWidthDp < 360 || screenHeightDp < 540

/**
 * Observes Jetpack WindowManager [FoldingFeature] state (Z Flip / Fold half-opened tabletop Flex Mode)
 * and compact cover-display dimensions so Kairo splits cleanly across the hinge crease.
 */
@Composable
fun rememberFoldablePosture(): FoldablePostureState {
    val context = LocalContext.current
    val activity = context.findActivity()
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val containerSize = windowInfo.containerSize
    val screenWidthDp = with(density) { containerSize.width.toDp().value.toInt() }
    val screenHeightDp = with(density) { containerSize.height.toDp().value.toInt() }
    val isCompactCover = isCompactCoverDimensions(screenWidthDp, screenHeightDp)
    val screenHeightPx = containerSize.height.toFloat()

    val posture by produceState(
        initialValue = FoldablePostureState(isCompactCoverScreen = isCompactCover),
        key1 = activity,
        key2 = containerSize.height,
        key3 = containerSize.width
    ) {
        if (activity == null) {
            value = FoldablePostureState(isCompactCoverScreen = isCompactCover)
            return@produceState
        }
        WindowInfoTracker.getOrCreate(activity)
            .windowLayoutInfo(activity)
            .map { info ->
                val fold = info.displayFeatures
                    .filterIsInstance<FoldingFeature>()
                    .firstOrNull { feature ->
                        feature.state == FoldingFeature.State.HALF_OPENED &&
                            feature.orientation == FoldingFeature.Orientation.HORIZONTAL
                    }
                if (fold != null && screenHeightPx > 0f) {
                    val bottomPx = (screenHeightPx - fold.bounds.bottom).coerceAtLeast(180f)
                    val gapPx = fold.bounds.height().coerceAtLeast(0)
                    FoldablePostureState(
                        isFlexSplit = true,
                        bottomPaneHeightDp = with(density) { bottomPx.toDp() },
                        hingeThicknessDp = with(density) { gapPx.toDp() }.coerceAtLeast(8.dp),
                        isCompactCoverScreen = isCompactCover
                    )
                } else {
                    FoldablePostureState(isCompactCoverScreen = isCompactCover)
                }
            }
            .collect { value = it }
    }

    return posture
}
