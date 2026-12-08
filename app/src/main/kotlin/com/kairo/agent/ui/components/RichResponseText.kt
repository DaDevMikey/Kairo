package com.kairo.agent.ui.components

import android.os.Build
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import com.kairo.agent.ui.components.kairoCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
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

/**
 * Renders assistant responses with selectable text, inline `code` & **bold** styling,
 * and dedicated fenced ```code blocks``` with a language header and one-tap Copy button.
 */
@Composable
fun RichResponseText(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = Color.Unspecified,
    isStreaming: Boolean = false
) {
    val palette = LocalKairoPalette.current
    val resolvedTextColor = if (textColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface else textColor
    val headingAccent = palette.accent
    val inlineCodeBg = palette.pill
    val segments = remember(text) { parseSegments(text) }

    SelectionContainer(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            segments.forEachIndexed { segIndex, segment ->
                when (segment) {
                    is ResponseSegment.Prose -> {
                        if (segment.text.isNotBlank()) {
                            val lines = segment.text.lines()
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                lines.forEachIndexed { lineIdx, line ->
                                    val trimmed = line.trimStart()
                                    if (trimmed.isNotEmpty()) {
                                        when {
                                            trimmed.startsWith("### ") -> {
                                                StreamingTextLine(
                                                    lineKey = segIndex to lineIdx,
                                                    rawText = trimmed.removePrefix("### "),
                                                    color = resolvedTextColor,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    headingAccent = headingAccent,
                                                    inlineCodeBg = inlineCodeBg,
                                                    isStreaming = isStreaming,
                                                    modifier = Modifier.padding(top = 4.dp)
                                                )
                                            }
                                            trimmed.startsWith("## ") -> {
                                                StreamingTextLine(
                                                    lineKey = segIndex to lineIdx,
                                                    rawText = trimmed.removePrefix("## "),
                                                    color = headingAccent,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    headingAccent = headingAccent,
                                                    inlineCodeBg = inlineCodeBg,
                                                    isStreaming = isStreaming,
                                                    modifier = Modifier.padding(top = 6.dp)
                                                )
                                            }
                                            trimmed.startsWith("# ") -> {
                                                StreamingTextLine(
                                                    lineKey = segIndex to lineIdx,
                                                    rawText = trimmed.removePrefix("# "),
                                                    color = headingAccent,
                                                    style = MaterialTheme.typography.titleLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    headingAccent = headingAccent,
                                                    inlineCodeBg = inlineCodeBg,
                                                    isStreaming = isStreaming,
                                                    modifier = Modifier.padding(top = 6.dp)
                                                )
                                            }
                                            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                                                val bulletText = "• " + trimmed.drop(2)
                                                StreamingTextLine(
                                                    lineKey = segIndex to lineIdx,
                                                    rawText = bulletText,
                                                    color = resolvedTextColor,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    headingAccent = headingAccent,
                                                    inlineCodeBg = inlineCodeBg,
                                                    isStreaming = isStreaming,
                                                    modifier = Modifier.padding(start = 6.dp)
                                                )
                                            }
                                            else -> {
                                                StreamingTextLine(
                                                    lineKey = segIndex to lineIdx,
                                                    rawText = line,
                                                    color = resolvedTextColor,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    headingAccent = headingAccent,
                                                    inlineCodeBg = inlineCodeBg,
                                                    isStreaming = isStreaming
                                                )
                                            }
                                        }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StreamingTextLine(
    lineKey: Any,
    rawText: String,
    color: Color,
    style: androidx.compose.ui.text.TextStyle,
    headingAccent: Color,
    inlineCodeBg: Color,
    isStreaming: Boolean,
    fontWeight: FontWeight? = null,
    modifier: Modifier = Modifier
) {
    if (!isStreaming) {
        Text(
            text = formatInlineMarkdown(rawText, headingAccent, inlineCodeBg),
            color = color,
            style = style,
            fontWeight = fontWeight,
            modifier = modifier
        )
        return
    }
    val words = remember(rawText) { rawText.split(' ') }
    FlowRow(modifier = modifier.fillMaxWidth()) {
        words.forEachIndexed { wordIdx, word ->
            val piece = if (wordIdx < words.lastIndex) "$word " else word
            StreamingRevealWord(wordKey = lineKey to wordIdx) { revealModifier ->
                Text(
                    text = formatInlineMarkdown(piece, headingAccent, inlineCodeBg),
                    color = color,
                    style = style,
                    fontWeight = fontWeight,
                    modifier = revealModifier
                )
            }
        }
    }
}

@Composable
private fun StreamingRevealWord(
    wordKey: Any,
    content: @Composable (Modifier) -> Unit
) {
    val progress = remember(wordKey) { Animatable(0f) }
    LaunchedEffect(wordKey) {
        if (progress.value < 1f) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)
            )
        }
    }
    val p = progress.value
    val blurDp = ((1f - p) * 10f).dp
    val revealModifier = Modifier
        .graphicsLayer {
            alpha = p
            translationX = (1f - p) * 14f
        }
        .then(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && p < 0.99f && blurDp > 0.2.dp) {
                Modifier.blur(blurDp)
            } else {
                Modifier
            }
        )
    content(revealModifier)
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = language.ifBlank { "code" },
                    color = palette.accent,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace
                )
                IconButton(
                    onClick = {
                        copyTextToClipboard(context, "Kairo Code", code, codeCopiedMsg)
                    },
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = copyCodeDesc,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Text(
                text = code,
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            )
        }
    }
}

private fun parseSegments(input: String): List<ResponseSegment> {
    val segments = mutableListOf<ResponseSegment>()
    val lines = input.lines()
    val proseBuffer = StringBuilder()
    val codeBuffer = StringBuilder()
    var inCodeBlock = false
    var currentLang = ""

    for (line in lines) {
        val trimmed = line.trimStart()
        if (trimmed.startsWith("```")) {
            if (!inCodeBlock) {
                if (proseBuffer.isNotEmpty()) {
                    segments.add(ResponseSegment.Prose(proseBuffer.toString().trimEnd()))
                    proseBuffer.clear()
                }
                inCodeBlock = true
                currentLang = trimmed.removePrefix("```").trim()
            } else {
                segments.add(
                    ResponseSegment.CodeBlock(
                        language = currentLang,
                        code = codeBuffer.toString().trimEnd()
                    )
                )
                codeBuffer.clear()
                currentLang = ""
                inCodeBlock = false
            }
        } else if (inCodeBlock) {
            if (codeBuffer.isNotEmpty()) codeBuffer.append('\n')
            codeBuffer.append(line)
        } else {
            if (proseBuffer.isNotEmpty()) proseBuffer.append('\n')
            proseBuffer.append(line)
        }
    }

    if (inCodeBlock) {
        segments.add(
            ResponseSegment.CodeBlock(
                language = currentLang,
                code = codeBuffer.toString().trimEnd()
            )
        )
    } else if (proseBuffer.isNotEmpty()) {
        segments.add(ResponseSegment.Prose(proseBuffer.toString().trimEnd()))
    }

    return segments
}

private fun formatInlineMarkdown(
    text: String,
    accentColor: Color = Color(0xFFA8C7FA),
    codeBgColor: Color = Color(0xFF282A2C)
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBgColor,
                            color = accentColor
                        )
                    ) {
                        append(" ${text.substring(i + 1, end)} ")
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}
