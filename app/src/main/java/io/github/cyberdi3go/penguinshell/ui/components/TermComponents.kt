/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cyberdi3go.penguinshell.R
import androidx.compose.ui.text.font.Font
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalTheme
import kotlin.math.roundToInt

/** JetBrains Mono NL 2.304 (OFL-1.1), solo regular y negrita. Licencia en third_party/jetbrains-mono/. */
val TermFont: FontFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

/** Botón con aspecto de terminal: borde fino, texto monoespaciado, objetivo táctil >= 48dp. */
@Composable
fun TermButton(
    text: String,
    theme: TerminalTheme,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = theme.foreground,
    big: Boolean = false,
    contentDescription: String? = null,
) {
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = if (big) 64.dp else 48.dp)
            .border(1.dp, color.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = color,
                fontFamily = TermFont,
                fontSize = if (big) 18.sp else 15.sp,
                fontWeight = if (big) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

/**
 * Botón de pánico: siempre visible, 48dp, independiente del motor.
 * Dibuja una casita con Canvas (no depende de fuentes ni de iconos externos).
 */
@Composable
fun PanicButton(
    theme: TerminalTheme,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = theme.error
    Box(
        modifier = modifier
            .size(48.dp)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(32.dp)) {
            val s = size.minDimension
            drawRoundRect(
                color = theme.background.copy(alpha = 0.85f),
                cornerRadius = CornerRadius(s * 0.2f),
            )
            drawRoundRect(
                color = color,
                cornerRadius = CornerRadius(s * 0.2f),
                style = Stroke(width = s * 0.06f),
            )
            val p = Path().apply {
                moveTo(s * 0.5f, s * 0.22f)
                lineTo(s * 0.78f, s * 0.48f)
                lineTo(s * 0.7f, s * 0.48f)
                lineTo(s * 0.7f, s * 0.78f)
                lineTo(s * 0.3f, s * 0.78f)
                lineTo(s * 0.3f, s * 0.48f)
                lineTo(s * 0.22f, s * 0.48f)
                close()
            }
            drawPath(p, color)
        }
    }
}

/**
 * Deslizador sencillo con aspecto de terminal (sin Material).
 * Accesible: expone rango y acción setProgress para TalkBack.
 */
@Composable
fun TermSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    theme: TerminalTheme,
    label: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableIntStateOf(1) }
    val change by rememberUpdatedState(onValueChange)
    val finished by rememberUpdatedState(onValueChangeFinished)
    val fraction = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)

    fun valueAt(x: Float): Float {
        val f = (x / widthPx.coerceAtLeast(1)).coerceIn(0f, 1f)
        return (range.start + f * (range.endInclusive - range.start)).roundToInt().toFloat()
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .onSizeChanged { widthPx = it.width }
            .semantics {
                contentDescription = label
                stateDescription = "${value.roundToInt()}"
                progressBarRangeInfo = ProgressBarRangeInfo(value, range, steps = 0)
                setProgress { target ->
                    change(target.coerceIn(range.start, range.endInclusive).roundToInt().toFloat())
                    finished()
                    true
                }
            }
            .pointerInput(range) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    change(valueAt(down.position.x))
                    down.consume()
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        change(valueAt(c.position.x))
                        c.consume()
                    }
                    finished()
                }
            },
    ) {
        val cy = size.height / 2
        val r = 9.dp.toPx()
        val usable = size.width
        drawLine(theme.dim, Offset(0f, cy), Offset(usable, cy), strokeWidth = 3.dp.toPx())
        drawLine(theme.foreground, Offset(0f, cy), Offset(usable * fraction, cy), strokeWidth = 3.dp.toPx())
        val cx = (usable * fraction).coerceIn(r, usable - r)
        drawRect(theme.cursor, topLeft = Offset(cx - r * 0.6f, cy - r), size = Size(r * 1.2f, r * 2))
    }
}

@Composable
fun TermLabel(
    text: String,
    theme: TerminalTheme,
    modifier: Modifier = Modifier,
    color: Color = theme.foreground,
    size: Int = 15,
    bold: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
        style = TextStyle(
            color = color,
            fontFamily = TermFont,
            fontSize = size.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        ),
    )
}

@Composable
fun TermTopBar(title: String, theme: TerminalTheme, onBack: () -> Unit, backLabel: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 48.dp), // la zona invisible de pánico (esquina) no tapa el título
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = backLabel }
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            TermLabel("←", theme, color = theme.dim, size = 18)
        }
        Spacer(Modifier.width(8.dp))
        TermLabel(title, theme, color = theme.dim, size = 15, maxLines = 2, modifier = Modifier.weight(1f))
    }
}

@Composable
fun Swatch(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(14.dp).background(color, RoundedCornerShape(2.dp)))
}
