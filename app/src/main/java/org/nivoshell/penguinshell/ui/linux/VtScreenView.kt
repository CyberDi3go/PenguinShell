/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

import org.nivoshell.penguinshell.ui.settings.themeSheet
import org.nivoshell.penguinshell.ui.settings.carried
import org.nivoshell.penguinshell.ui.settings.rememberSheetMotion
import org.nivoshell.penguinshell.ui.settings.SheetButton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nivoshell.penguinshell.ui.ansi.AnsiParser
import org.nivoshell.penguinshell.ui.components.onCleanTap
import org.nivoshell.penguinshell.ui.theme.TerminalTheme

/**
 * Pinta la [VtScreen] de la pantalla completa: rejilla monoespaciada de filas ×
 * columnas con los colores del tema, los estilos y el cursor. Mide cuántas celdas caben y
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
    if (idx == 0) default else AnsiParser.color256(idx - 1, theme) ?: default

/** Estilo de una celda de [VtScreen], igual a pantalla completa y en las pestañas. */
internal fun cellStyle(attr: Int, theme: TerminalTheme, inverse: Boolean = VtScreen.inverse(attr)): SpanStyle {
    var fg = color(VtScreen.fg(attr), theme, theme.foreground)
    var bg = color(VtScreen.bg(attr), theme, Color.Unspecified)
    if (inverse) {
        val oldFg = fg
        fg = if (bg == Color.Unspecified) theme.background else bg
        bg = oldFg
    }
    if (attr and VtScreen.DIM != 0) fg = fg.copy(alpha = .6f)
    return SpanStyle(
        color = fg, background = bg, fontWeight = if (VtScreen.bold(attr)) FontWeight.Bold else null,
        fontStyle = if (attr and VtScreen.ITALIC != 0) FontStyle.Italic else null,
        textDecoration = if (attr and VtScreen.UNDERLINE != 0) TextDecoration.Underline else null
    )
}

private fun rowText(screen: VtScreen, row: Int, theme: TerminalTheme): AnnotatedString = buildAnnotatedString {
    screen.forEachRun(row) { text, attr, cursor ->
        withStyle(cellStyle(attr, theme, VtScreen.inverse(attr) xor cursor)) {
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
                .carried(rememberSheetMotion(hostAnimates = false, dismiss = onNo))
                .themeSheet(theme.background)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BasicText("¿Reiniciar la sesión ahora?", style = style)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetButton("Sí", theme.prompt, onYes, Modifier.weight(1f).focusRequester(yesFocus), strong = true)
                SheetButton("No", theme.foreground, onNo, Modifier.weight(1f))
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { yesFocus.requestFocus() } }
}

/** Espera de estabilización de las medidas de la rejilla antes de redimensionar el pty. */
object ResizeDebounce {
    const val MS = 120L
}
