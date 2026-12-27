package com.kairo.agent.ui.components

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import com.kairo.agent.ui.components.KairoIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.kairo.agent.ui.components.KairoSurface as Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.isActive
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairo.agent.R
import com.kairo.agent.ui.theme.LocalKairoPalette

private sealed interface ResponseSegment {
    data class Prose(val text: String) : ResponseSegment
    data class CodeBlock(val language: String, val code: String) : ResponseSegment
}

private const val REVEAL_BASE_CHARS_PER_SEC = 55f
private const val REVEAL_BLUR_WINDOW_CHARS = 12f
private const val STREAM_HAPTIC_MIN_INTERVAL_MS = 70L
private val FENCE_REGEX = Regex("```([a-zA-Z0-9_+-]*)\\n([\\s\\S]*?)```")
private val INLINE_TOKEN_REGEX = Regex("(`[^`]+`|\\*\\*[^*]+\\*\\*)")

/**
 * Renders assistant responses with selectable text, inline `code` & **bold** styling,
 * dedicated fenced ```code blocks```, a smooth precalculated-speed blur reveal, and
 * letter-for-letter haptic ticks while streaming.
 */
@Composable
fun RichResponseText(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = Color.Unspecified,
    isStreaming: Boolean = false,
    typingHapticsEnabled: Boolean = false
) {
    val palette = LocalKairoPalette.current
    val resolvedTextColor = if (textColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface else textColor
    val headingAccent = palette.accent
    val inlineCodeBg = palette.pill
    val segments = remember(text) { parseSegments(text) }
    val view = LocalView.current

    val totalProseChars = remember(segments) {
        segments.sumOf { seg ->
            when (seg) {
                is ResponseSegment.Prose -> seg.text.length
                is ResponseSegment.CodeBlock -> 0
            }
        }
    }

    val currentTotalProseChars by rememberUpdatedState(totalProseChars)
    val currentText by rememberUpdatedState(text)
    val currentTypingHapticsEnabled by rememberUpdatedState(typingHapticsEnabled)

    var revealedFloat by remember {
        mutableFloatStateOf(if (isStreaming) 0f else totalProseChars.toFloat())
    }
    var lastHapticCharIdx by remember { mutableIntStateOf(-1) }
    var lastHapticMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isStreaming) {
        if (!isStreaming) {
            revealedFloat = currentTotalProseChars.toFloat()
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (kotlin.coroutines.coroutineContext.isActive) {
            withFrameNanos { frameNanos ->
                if (lastNanos == 0L) {
                    lastNanos = frameNanos
                    return@withFrameNanos
                }
                val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = frameNanos
                val targetChars = currentTotalProseChars.toFloat()
                if (revealedFloat < targetChars) {
                    val backlog = (targetChars - revealedFloat).coerceAtLeast(0f)
                    // Smooth precalculated cadence that gently accelerates if tokens arrive faster.
                    val speed = REVEAL_BASE_CHARS_PER_SEC + (backlog - 28f).coerceAtLeast(0f) * 2.2f
                    revealedFloat = (revealedFloat + speed * dtSec).coerceAtMost(targetChars)

                    val curIdx = revealedFloat.toInt()
                    val nowMs = SystemClock.uptimeMillis()
                    if (currentTypingHapticsEnabled &&
                        curIdx > lastHapticCharIdx &&
                        curIdx <= currentText.length &&
                        nowMs - lastHapticMs >= STREAM_HAPTIC_MIN_INTERVAL_MS
                    ) {
                        val ch = currentText.getOrNull(curIdx - 1)
                        if (ch != null && !ch.isWhitespace()) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            lastHapticMs = nowMs
                        }
                        lastHapticCharIdx = curIdx
                    }
                }
            }
        }
    }

    SelectionContainer(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            var proseOffset = 0
            segments.forEach { segment ->
                when (segment) {
                    is ResponseSegment.Prose -> {
                        val segStart = proseOffset
                        proseOffset += segment.text.length
                        if (segment.text.isNotBlank()) {
                            val lines = segment.text.lines()
                            var lineOffsetInSeg = 0
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                lines.forEach { line ->
                                    val lineStartGlobal = segStart + lineOffsetInSeg
                                    lineOffsetInSeg += line.length + 1
                                    val trimmed = line.trimStart()
                                    if (trimmed.isNotEmpty()) {
                                        val localReveal = if (!isStreaming) {
                                            Float.MAX_VALUE
                                        } else {
                                            (revealedFloat - lineStartGlobal).coerceAtLeast(0f)
                                        }
                                        val (renderedText, baseColor, textStyle, weight, extraMod) = when {
                                            trimmed.startsWith("### ") -> LineSpec(
                                                trimmed.removePrefix("### "),
                                                resolvedTextColor,
                                                MaterialTheme.typography.titleSmall,
                                                FontWeight.SemiBold,
                                                Modifier.padding(top = 4.dp)
                                            )
                                            trimmed.startsWith("## ") -> LineSpec(
                                                trimmed.removePrefix("## "),
                                                headingAccent,
                                                MaterialTheme.typography.titleMedium,
                                                FontWeight.Bold,
                                                Modifier.padding(top = 6.dp)
                                            )
                                            trimmed.startsWith("# ") -> LineSpec(
                                                trimmed.removePrefix("# "),
                                                headingAccent,
                                                MaterialTheme.typography.titleLarge,
                                                FontWeight.Bold,
                                                Modifier.padding(top = 6.dp)
                                            )
                                            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> LineSpec(
                                                "• " + trimmed.drop(2),
                                                resolvedTextColor,
                                                MaterialTheme.typography.bodyMedium,
                                                null,
                                                Modifier.padding(start = 6.dp)
                                            )
                                            else -> LineSpec(
                                                line,
                                                resolvedTextColor,
                                                MaterialTheme.typography.bodyLarge,
                                                null,
                                                Modifier
                                            )
                                        }
                                        val annotated = formatInlineMarkdown(renderedText, headingAccent, inlineCodeBg)
                                        val finalAnnotated = if (isStreaming && localReveal < annotated.length + REVEAL_BLUR_WINDOW_CHARS) {
                                            applyBlurRevealWindow(annotated, baseColor, localReveal)
                                        } else {
                                            annotated
                                        }
                                        Text(
                                            text = finalAnnotated,
                                            color = baseColor,
                                            style = textStyle,
                                            fontWeight = weight,
                                            modifier = extraMod
                                        )
                                    }
                                }
                            }
                        }
                    }
                    is ResponseSegment.CodeBlock -> {
                        CodeBlockCard(
                            language = segment.language,
                            code = segment.code
                        )
                    }
                }
            }
        }
    }
}

private data class LineSpec(
    val text: String,
    val color: Color,
    val style: androidx.compose.ui.text.TextStyle,
    val weight: FontWeight?,
    val modifier: Modifier
)

private fun applyBlurRevealWindow(
    source: AnnotatedString,
    baseColor: Color,
    revealPos: Float
): AnnotatedString {
    if (source.isEmpty()) return source
    return buildAnnotatedString {
        append(source)
        for (i in source.indices) {
            val dist = i.toFloat() - (revealPos - REVEAL_BLUR_WINDOW_CHARS)
            if (dist > 0f) {
                val p = (1f - dist / REVEAL_BLUR_WINDOW_CHARS).coerceIn(0f, 1f)
                val blurRadius = if (p <= 0.01f) 0f else (1f - p) * 18f
                addStyle(
                    style = SpanStyle(
                        color = baseColor.copy(alpha = p),
                        shadow = if (blurRadius > 0.5f) {
                            Shadow(
                                color = baseColor.copy(alpha = (1f - p) * 0.85f),
                                blurRadius = blurRadius
                            )
                        } else {
                            null
                        }
                    ),
                    start = i,
                    end = i + 1
                )
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String
) {
    val palette = LocalKairoPalette.current
    val context = LocalContext.current
    val codeCopiedMsg = stringResource(R.string.code_copied)
    val copyCodeDesc = stringResource(R.string.copy_code)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, kairoCornerShape(12.dp)),
        shape = kairoCornerShape(12.dp),
        color = palette.bg
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DisableSelection {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = language.ifBlank { "code" }.uppercase(),
                        color = palette.accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(
                        onClick = { copyTextToClipboard(context, "Kairo Code", code, codeCopiedMsg) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = copyCodeDesc,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            Text(
                text = code,
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            )
        }
    }
}

private fun parseSegments(input: String): List<ResponseSegment> {
    val result = mutableListOf<ResponseSegment>()
    var cursor = 0

    for (match in FENCE_REGEX.findAll(input)) {
        if (match.range.first > cursor) {
            result += ResponseSegment.Prose(input.substring(cursor, match.range.first))
        }
        val lang = match.groupValues[1].trim()
        val code = match.groupValues[2].trimEnd('\n')
        result += ResponseSegment.CodeBlock(language = lang, code = code)
        cursor = match.range.last + 1
    }

    if (cursor < input.length) {
        result += ResponseSegment.Prose(input.substring(cursor))
    }

    return if (result.isEmpty()) listOf(ResponseSegment.Prose(input)) else result
}

private fun formatInlineMarkdown(
    text: String,
    accentColor: Color,
    inlineCodeBg: Color
): AnnotatedString {
    return buildAnnotatedString {
        var cursor = 0
        for (match in INLINE_TOKEN_REGEX.findAll(text)) {
            if (match.range.first > cursor) {
                append(text.substring(cursor, match.range.first))
            }
            val token = match.value
            when {
                token.startsWith("`") && token.endsWith("`") && token.length >= 2 -> {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = inlineCodeBg,
                            color = accentColor,
                            fontSize = 13.sp
                        )
                    ) {
                        append(" ${token.substring(1, token.length - 1)} ")
                    }
                }
                token.startsWith("**") && token.endsWith("**") && token.length >= 4 -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(token.substring(2, token.length - 2))
                    }
                }
                else -> append(token)
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            append(text.substring(cursor))
        }
    }
}
