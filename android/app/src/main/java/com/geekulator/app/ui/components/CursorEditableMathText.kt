package com.geekulator.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import kotlinx.coroutines.delay

/**
 * Draw-phase blinking cursor alpha (`State<Float>` read strictly inside `drawWithContent`,
 * zero recomposition per blink frame). Snaps solid immediately on every edit or cursor move.
 */
@Composable
fun rememberBlinkingCursorAlpha(
    active: Boolean,
    resetKey: Any?,
): State<Float> {
    val alpha = remember { Animatable(if (active) 1f else 0f) }
    LaunchedEffect(active, resetKey) {
        if (!active) {
            alpha.snapTo(0f)
            return@LaunchedEffect
        }
        alpha.snapTo(1f)
        delay(520L)
        while (true) {
            alpha.animateTo(0f, animationSpec = tween(durationMillis = 120))
            delay(400L)
            alpha.animateTo(1f, animationSpec = tween(durationMillis = 120))
            delay(460L)
        }
    }
    return alpha.asState()
}

/** Inserts [token] at [cursor] inside [text] and returns `(updatedText, newCursor)`. */
fun insertAtCursor(text: String, cursor: Int, token: String): Pair<String, Int> {
    val pos = cursor.coerceIn(0, text.length)
    val updated = text.substring(0, pos) + token + text.substring(pos)
    return updated to (pos + token.length)
}

/**
 * Deletes the character or known math function prefix immediately preceding [cursor]
 * and returns `(updatedText, newCursor)`.
 */
fun deleteAtCursor(text: String, cursor: Int): Pair<String, Int> {
    val pos = cursor.coerceIn(0, text.length)
    if (pos == 0) return text to 0
    val prefix = text.substring(0, pos)
    val suffix = text.substring(pos)
    val functionTokens = listOf("sqrt(", "sin(", "cos(", "tan(", "ln(", "e^(")
    for (tok in functionTokens) {
        if (prefix.endsWith(tok)) {
            val newPos = pos - tok.length
            return (text.substring(0, newPos) + suffix) to newPos
        }
    }
    val newPos = pos - 1
    return (text.substring(0, newPos) + suffix) to newPos
}

/**
 * Counts how many closing parentheses `)` are needed to balance unclosed `(`
 * in [expression]. Unmatched closing parentheses are ignored.
 */
fun computeMissingClosingParens(expression: String): Int {
    var openDepth = 0
    for (ch in expression) {
        when (ch) {
            '(' -> openDepth++
            ')' -> if (openDepth > 0) openDepth--
        }
    }
    return openDepth
}

/**
 * Custom-keypad-friendly math text display with:
 * - Zero-recomposition blinking caret drawn via `drawWithContent` (`TextLayoutResult.getCursorRect`)
 * - Tap-anywhere-to-position cursor (`TextLayoutResult.getOffsetForPosition`)
 * - Never summons the system soft keyboard
 */
@Composable
fun CursorEditableMathText(
    text: String,
    cursorPosition: Int,
    onCursorChange: (Int) -> Unit,
    focused: Boolean,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    annotatedText: AnnotatedString? = null,
    ghostSuffix: String = "",
    ghostSuffixColor: Color = color.copy(alpha = 0.34f),
    placeholder: String = "",
    placeholderColor: Color = color.copy(alpha = 0.45f),
    cursorColor: Color = MaterialTheme.colorScheme.primary,
    textAlign: TextAlign = TextAlign.Start,
    maxLines: Int = 1,
    softWrap: Boolean = true,
    overflow: TextOverflow = TextOverflow.Clip,
    onTapContainer: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    val clampedCursor = cursorPosition.coerceIn(0, text.length)
    val cursorAlphaState = rememberBlinkingCursorAlpha(
        active = focused,
        resetKey = text to clampedCursor,
    )

    val latestText by rememberUpdatedState(text)
    val latestCursor by rememberUpdatedState(clampedCursor)
    val latestOnCursorChange by rememberUpdatedState(onCursorChange)
    val latestOnTapContainer by rememberUpdatedState(onTapContainer)
    val latestOnLongPress by rememberUpdatedState(onLongPress)
    val latestLayout by rememberUpdatedState(layoutResult)
    val latestHapticsEnabled by rememberUpdatedState(prefs.hapticsEnabled)

    val displayAnnotated = when {
        text.isEmpty() -> AnnotatedString(placeholder)
        ghostSuffix.isNotEmpty() -> buildAnnotatedString {
            if (annotatedText != null) {
                append(annotatedText)
            } else {
                append(text)
            }
            withStyle(SpanStyle(color = ghostSuffixColor)) {
                append(ghostSuffix)
            }
        }
        annotatedText != null -> annotatedText
        else -> AnnotatedString(text)
    }
    val displayColor = if (text.isEmpty()) placeholderColor else color

    val interactionAndCaretModifier = Modifier
        .pointerInput(onLongPress != null) {
            detectTapGestures(
                onLongPress = if (onLongPress != null) {
                    {
                        if (latestHapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        latestOnLongPress?.invoke()
                    }
                } else {
                    null
                },
                onTap = { tapOffset ->
                    latestOnTapContainer?.invoke()
                    val curText = latestText
                    val layout = latestLayout
                    val targetOffset = if (curText.isEmpty() || layout == null) {
                        0
                    } else {
                        layout.getOffsetForPosition(tapOffset).coerceIn(0, curText.length)
                    }
                    if (latestHapticsEnabled && targetOffset != latestCursor) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    latestOnCursorChange(targetOffset)
                },
            )
        }
        .drawWithContent {
            drawContent()
            val caretAlpha = cursorAlphaState.value
            if (caretAlpha <= 0.01f) return@drawWithContent

            val strokeW = 2.2.dp.toPx()
            val layout = layoutResult
            if (text.isNotEmpty() && layout != null) {
                val safeCursor = clampedCursor.coerceIn(0, layout.layoutInput.text.length)
                val rect = layout.getCursorRect(safeCursor)
                val x = rect.left.coerceIn(
                    strokeW * 0.5f,
                    (size.width - strokeW * 0.5f).coerceAtLeast(strokeW * 0.5f),
                )
                val top = (rect.top + 1.5.dp.toPx()).coerceAtLeast(0f)
                val bottom = (rect.bottom - 1.5.dp.toPx()).coerceAtLeast(top + 4.dp.toPx())
                drawLine(
                    color = cursorColor.copy(alpha = caretAlpha),
                    start = Offset(x, top),
                    end = Offset(x, bottom),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )
            } else {
                val x = when (textAlign) {
                    TextAlign.End, TextAlign.Right ->
                        (size.width - strokeW * 0.5f).coerceAtLeast(strokeW * 0.5f)
                    TextAlign.Center -> size.width * 0.5f
                    else -> strokeW * 0.5f
                }
                val vPad = (size.height * 0.14f).coerceAtMost(4.dp.toPx())
                drawLine(
                    color = cursorColor.copy(alpha = caretAlpha),
                    start = Offset(x, vPad),
                    end = Offset(x, (size.height - vPad).coerceAtLeast(vPad + 4.dp.toPx())),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )
            }
        }

    if (text.isNotEmpty() && onLongPress == null) {
        SelectionContainer(modifier = modifier) {
            Text(
                text = displayAnnotated,
                style = style,
                color = displayColor,
                textAlign = textAlign,
                maxLines = maxLines,
                softWrap = softWrap,
                overflow = overflow,
                onTextLayout = { layoutResult = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .then(interactionAndCaretModifier),
            )
        }
    } else {
        Text(
            text = displayAnnotated,
            style = style,
            color = displayColor,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layoutResult = it },
            modifier = modifier.then(interactionAndCaretModifier),
        )
    }
}
