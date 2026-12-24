/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nivoshell.penguinshell.ui.components.onCleanTap
import org.nivoshell.penguinshell.ui.theme.TerminalTheme

/**
 * Pinta la [VtScreen] de la pantalla completa: rejilla monoespaciada de filas ×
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
            // El gesto de toque deja pasar el pellizco y el desplazamiento del historial.
            .onCleanTap(onTap)
            .semantics { contentDescription = "Terminal a pantalla completa" },
    ) {
        val cols = (constraints.maxWidth / cell.width.coerceAtLeast(1)).coerceAtLeast(VtScreen.MIN)
        val rows = (constraints.maxHeight / cell.height.coerceAtLeast(1)).coerceAtLeast(VtScreen.MIN)
        // Al abrir se aplica el tamaño de inmediato. Durante un giro o al abrir el teclado
        // esperamos a que se estabilice la medida, porque cada TIOCSWINSZ redibuja nano.
        val sized = remember { BooleanArray(1) }
        LaunchedEffect(cols, rows) {
            if (sized[0]) kotlinx.coroutines.delay(ResizeDebounce.MS)
            sized[0] = true
            onSize(cols, rows)
        }
        // La vista puede haber cambiado de tamaño mientras la rejilla espera el redimensionado.
        val lines = remember(screen, version, theme) { screen.mapRows { rowText(screen, it, theme) } }
        Column {
            lines.forEach { BasicText(it, style = gridStyle, maxLines = 1, softWrap = false) }
        }
    }
}

private fun color(idx: Int, theme: TerminalTheme, default: Color): Color =
    if (idx == 0) default else theme.palette.getOrNull(idx - 1) ?: default

private fun rowText(screen: VtScreen, row: Int, theme: TerminalTheme): AnnotatedString = buildAnnotatedString {
    screen.forEachRun(row) { text, attr, cursor ->
        var fg = color(VtScreen.fg(attr), theme, theme.foreground)
        var bg = color(VtScreen.bg(attr), theme, Color.Unspecified)
        if (VtScreen.inverse(attr) xor cursor) {
            val oldFg = fg
            fg = if (bg == Color.Unspecified) theme.background else bg
            bg = oldFg
        }
        val weight = if (VtScreen.bold(attr)) FontWeight.Bold else null
        withStyle(SpanStyle(color = fg, background = bg, fontWeight = weight)) {
            append(text)
        }
    }
}

/** Diálogo tras `linux red off` con sesión abierta. Sí es la opción por defecto (con el foco). */
@Composable
fun RestartSessionDialog(theme: TerminalTheme, onYes: () -> Unit, onNo: () -> Unit) {
    val style = TextStyle(color = theme.foreground, fontFamily = org.nivoshell.penguinshell.ui.components.TermFont, fontSize = 16.sp)
    val yesFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.ui.window.Dialog(onDismissRequest = onNo) {
        Column(
            Modifier
                .background(theme.background, RoundedCornerShape(6.dp))
                .border(1.dp, theme.dim, RoundedCornerShape(6.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BasicText("¿Reiniciar la sesión ahora?", style = style)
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
        style = TextStyle(color = color, fontFamily = org.nivoshell.penguinshell.ui.components.TermFont, fontSize = 16.sp,
            fontWeight = if (primary) FontWeight.Bold else null),
        modifier = modifier
            .heightIn(min = 48.dp)
            .border(1.dp, color, RoundedCornerShape(4.dp))
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 18.dp, vertical = 12.dp),
    )
}

/** Espera de estabilización de las medidas de la rejilla antes de redimensionar el pty. */
object ResizeDebounce {
    const val MS = 120L
}
