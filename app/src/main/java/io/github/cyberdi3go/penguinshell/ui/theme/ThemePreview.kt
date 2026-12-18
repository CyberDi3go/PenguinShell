/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt

/**
 * 1.3.0: vista previa de `theme` / `theme list`. Una línea por tema, pintada con sus propios
 * colores (fondo, prompt, texto y 12 muestras ANSI) en color de 24 bits, que AnsiParser entiende.
 * Lógica pura: se prueba en JVM.
 */
object ThemePreview {
    private const val ESC = "\u001B["
    private const val RESET = "\u001B[0m"
    private const val NAME_WIDTH = 17
    /** Muestras: rojo..cian normales y brillantes (sin negro ni blanco, que se confunden con el fondo). */
    private val SWATCHES = listOf(1, 2, 3, 4, 5, 6, 9, 10, 11, 12, 13, 14)

    private fun rgb(c: Color): String =
        "${(c.red * 255).roundToInt()};${(c.green * 255).roundToInt()};${(c.blue * 255).roundToInt()}"

    private fun fg(c: Color) = "${ESC}38;2;${rgb(c)}m"
    private fun bg(c: Color) = "${ESC}48;2;${rgb(c)}m"

    /** Una línea: `* $ nombre   ████…` con el fondo del tema. [current] marca el tema activo. */
    fun line(t: TerminalTheme, current: Boolean): String = buildString {
        append(if (current) "* " else "  ")
        append(bg(t.background))
        append(fg(t.prompt)).append(" $ ")
        append(fg(t.foreground)).append(t.id.padEnd(NAME_WIDTH))
        for (i in SWATCHES) append(fg(t.palette[i])).append('█')
        append(' ')
        append(RESET)
    }

    fun lines(currentId: String?): List<String> {
        val cur = TerminalThemes.canonical(currentId)
        return TerminalThemes.all.map { line(it, it.id == cur) } + "Usage: theme <name>"
    }
}
