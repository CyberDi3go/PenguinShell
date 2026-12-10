/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import io.github.cyberdi3go.penguinshell.ui.components.onCleanTap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalTheme

/**
 * pinta la [VtScreen] de la pantalla completa: rejilla monoespaciada de filas ×
 * columnas con los 16 colores del tema, negrita, inverso y el cursor. Mide cuántas celdas caben y
 * lo pasa a [onSize] (que redimensiona la rejilla y el pty).
 */
@Composable
fun VtScreenView(
    screen: VtScreen,
    version: Int,
    theme: TerminalTheme,
    style: TextStyle,
    onSize: (cols: Int, rows: Int) -> Unit,
    modifier: Modifier = Modifier,
    onTap: () -> Unit = {},
) {
    val gridStyle = remember(style) { style.copy(lineHeight = (style.fontSize.value * 1.2f).sp) }
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val cell = remember(gridStyle) { measurer.measure("M", gridStyle).size }
    BoxWithConstraints(
        modifier.fillMaxSize().background(theme.background)
 // toque limpio (no clickable): no se come el pellizco, el scroll ni el historial.
            .onCleanTap(onTap)
            .semantics { contentDescription = "Full-screen terminal" },
    ) {
        val cols = (constraints.maxWidth / cell.width.coerceAtLeast(1)).coerceAtLeast(VtScreen.MIN)
        val rows = (constraints.maxHeight / cell.height.coerceAtLeast(1)).coerceAtLeast(VtScreen.MIN)
 // el primer tamaño se aplica ya; los cambios posteriores (teclado, giro) esperan a que se
 // estabilicen para no mandar varios TIOCSWINSZ seguidos (cada uno hace redibujar a nano).
        val sized = remember { BooleanArray(1) }
        LaunchedEffect(cols, rows) {
            if (sized[0]) kotlinx.coroutines.delay(ResizeDebounce.MS)
            sized[0] = true
            onSize(cols, rows)
        }
 // las filas son las de la REJILLA (no la `rows` medida de la vista, que la tapaba y sacaba de rango).
        val lines = remember(version, theme) { screen.mapRows { rowText(screen, it, theme) } }
        Column {
            lines.forEach { BasicText(it, style = gridStyle, maxLines = 1, softWrap = false) }
        }
    }
}

private fun color(idx: Int, theme: TerminalTheme, default: Color): Color =
    if (idx == 0) default else theme.palette.getOrNull(idx - 1) ?: default

private fun rowText(s: VtScreen, r: Int, theme: TerminalTheme): AnnotatedString = buildAnnotatedString {
    var c = 0
    while (c < s.cols) {
        val a = s.attrAt(r, c)
        val cursor = s.cursorVisible && r == s.cursorRow && c == s.cursorCol
        var end = c + 1
        if (!cursor) {
            while (end < s.cols && s.attrAt(r, end) == a && !(s.cursorVisible && r == s.cursorRow && end == s.cursorCol)) end++
        }
        var fg = color(VtScreen.fg(a), theme, theme.foreground)
        var bg = color(VtScreen.bg(a), theme, Color.Unspecified)
        if (VtScreen.inverse(a) xor cursor) {
            val oldFg = fg
            fg = if (bg == Color.Unspecified) theme.background else bg
            bg = oldFg
        }
        val sb = StringBuilder(end - c)
        for (x in c until end) sb.append(s.charAt(r, x))
        withStyle(SpanStyle(color = fg, background = bg, fontWeight = if (VtScreen.bold(a)) FontWeight.Bold else null)) {
            append(sb.toString())
        }
        c = end
    }
}

/** diálogo tras `linux red off` con sesión abierta. Sí es la opción por defecto (con el foco). */
@Composable
fun RestartSessionDialog(theme: TerminalTheme, onYes: () -> Unit, onNo: () -> Unit) {
    val style = TextStyle(color = theme.foreground, fontFamily = io.github.cyberdi3go.penguinshell.ui.components.TermFont, fontSize = 16.sp)
    val yesFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.ui.window.Dialog(onDismissRequest = onNo) {
        Column(
            Modifier
                .background(theme.background, RoundedCornerShape(6.dp))
                .border(1.dp, theme.dim, RoundedCornerShape(6.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BasicText("Restart the session now?", style = style)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                DialogButton("Yes", theme, primary = true, onClick = onYes, modifier = Modifier.focusRequester(yesFocus))
                DialogButton("No", theme, primary = false, onClick = onNo)
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { yesFocus.requestFocus() } }
}

@Composable
private fun DialogButton(label: String, theme: TerminalTheme, primary: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = if (primary) theme.prompt else theme.foreground
    BasicText(
        label,
        style = TextStyle(color = color, fontFamily = io.github.cyberdi3go.penguinshell.ui.components.TermFont, fontSize = 16.sp,
            fontWeight = if (primary) FontWeight.Bold else null),
        modifier = modifier
            .heightIn(min = 48.dp)
            .border(1.dp, color, RoundedCornerShape(4.dp))
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 18.dp, vertical = 12.dp),
    )
}

/** espera de estabilización de las medidas de la rejilla antes de redimensionar el pty. */
object ResizeDebounce {
    const val MS = 120L
}
