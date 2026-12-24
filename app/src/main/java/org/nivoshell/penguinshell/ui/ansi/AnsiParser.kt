/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.ansi

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import org.nivoshell.penguinshell.ui.theme.TerminalTheme

/**
 * Convierte texto con secuencias ANSI SGR (ESC[...m) en AnnotatedString.
 * Soporta: 0, 1, 2, 3, 4, 7, 22, 23, 24, 27, 30-37, 39, 40-47, 49, 90-97, 100-107,
 * 38;5;n / 48;5;n (256 colores) y 38;2;r;g;b / 48;2;r;g;b (color real).
 * El resto de secuencias CSI/OSC se descartan sin pintarse.
 * Sin estado global: seguro de llamar desde cualquier hilo.
 */
object AnsiParser {
    private const val ESC = '\u001B'
    private const val BEL = '\u0007'

    private data class Sgr(
        val fg: Color? = null,
        val bg: Color? = null,
        val bold: Boolean = false,
        val dim: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val inverse: Boolean = false,
    ) {
        val isDefault: Boolean get() = this == DEFAULT

        companion object {
            val DEFAULT = Sgr()
        }
    }

    /** Quita todas las secuencias de escape (para copiar o leer en voz alta). */
    fun strip(text: String): String {
        if (text.indexOf(ESC) < 0) return normalize(text)
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == ESC) {
                i = skipEscape(text, i)
            } else {
                sb.append(c)
                i++
            }
        }
        return normalize(sb.toString())
    }

    fun parse(text: String, theme: TerminalTheme, defaultColor: Color): AnnotatedString {
        if (text.indexOf(ESC) < 0) return AnnotatedString(normalize(text))
        val out = AnnotatedString.Builder(text.length)
        var state = Sgr.DEFAULT
        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]
            if (c == ESC) {
                if (i + 1 < n && text[i + 1] == '[') {
                    var j = i + 2
                    while (j < n && text[j] !in '@'..'~') j++
                    if (j >= n) break // secuencia incompleta: se descarta el resto
                    if (text[j] == 'm') state = applySgr(state, text.substring(i + 2, j), theme)
                    i = j + 1
                } else {
                    i = skipEscape(text, i)
                }
                continue
            }
            var k = text.indexOf(ESC, i)
            if (k < 0) k = n
            val chunk = normalize(text.substring(i, k))
            if (state.isDefault) {
                out.append(chunk)
            } else {
                val idx = out.pushStyle(toSpan(state, theme, defaultColor))
                out.append(chunk)
                out.pop(idx)
            }
            i = k
        }
        return out.toAnnotatedString()
    }

    private fun normalize(s: String): String =
        if (s.indexOf('\r') < 0 && s.indexOf('\t') < 0) s
        else s.replace("\r", "").replace("\t", "    ")

    /** Salta una secuencia de escape que empieza en [start] (ESC). Devuelve el índice siguiente. */
    private fun skipEscape(text: String, start: Int): Int {
        val n = text.length
        if (start + 1 >= n) return n
        return when (text[start + 1]) {
            '[' -> {
                var j = start + 2
                while (j < n && text[j] !in '@'..'~') j++
                minOf(j + 1, n)
            }
            ']' -> { // OSC: termina en BEL o ESC \
                var j = start + 2
                while (j < n) {
                    if (text[j] == BEL) return j + 1
                    if (text[j] == ESC && j + 1 < n && text[j + 1] == '\\') return j + 2
                    j++
                }
                n
            }
            else -> minOf(start + 2, n)
        }
    }

    private fun toSpan(s: Sgr, theme: TerminalTheme, defaultColor: Color): SpanStyle {
        var fg = s.fg
        var bg = s.bg
        if (s.inverse) {
            val f = fg ?: defaultColor
            fg = bg ?: theme.background
            bg = f
        }
        if (s.dim) fg = (fg ?: defaultColor).copy(alpha = 0.6f)
        return SpanStyle(
            color = fg ?: Color.Unspecified,
            background = bg ?: Color.Unspecified,
            fontWeight = if (s.bold) FontWeight.Bold else null,
            fontStyle = if (s.italic) FontStyle.Italic else null,
            textDecoration = if (s.underline) TextDecoration.Underline else null,
        )
    }

    private fun applySgr(start: Sgr, params: String, theme: TerminalTheme): Sgr {
        if (params.isEmpty()) return Sgr.DEFAULT
        // `4:3` is one code with a detail. Read as two, the 3 turned the italics on.
        val codes = params.split(';').flatMap { field ->
            val parts = field.split(':').map { it.toIntOrNull() ?: 0 }
            when {
                parts.size == 1 -> parts
                parts[0] == 38 || parts[0] == 48 ->
                    if (parts[1] == 2 && parts.size >= 6) parts.take(2) + parts.subList(3, 6) else parts
                parts[0] == 4 && parts[1] == 0 -> listOf(24)
                else -> parts.take(1)
            }
        }
        var s = start
        var i = 0
        while (i < codes.size) {
            when (val c = codes[i]) {
                0 -> s = Sgr.DEFAULT
                1 -> s = s.copy(bold = true)
                2 -> s = s.copy(dim = true)
                3 -> s = s.copy(italic = true)
                4 -> s = s.copy(underline = true)
                7 -> s = s.copy(inverse = true)
                22 -> s = s.copy(bold = false, dim = false)
                23 -> s = s.copy(italic = false)
                24 -> s = s.copy(underline = false)
                27 -> s = s.copy(inverse = false)
                in 30..37 -> s = s.copy(fg = theme.palette[c - 30])
                39 -> s = s.copy(fg = null)
                in 40..47 -> s = s.copy(bg = theme.palette[c - 40])
                49 -> s = s.copy(bg = null)
                in 90..97 -> s = s.copy(fg = theme.palette[c - 90 + 8])
                in 100..107 -> s = s.copy(bg = theme.palette[c - 100 + 8])
                38, 48 -> {
                    val mode = codes.getOrNull(i + 1)
                    var color: Color? = null
                    if (mode == 5) {
                        codes.getOrNull(i + 2)?.let { color = color256(it, theme) }
                        i += 2
                    } else if (mode == 2) {
                        val r = codes.getOrNull(i + 2)
                        val g = codes.getOrNull(i + 3)
                        val b = codes.getOrNull(i + 4)
                        if (r != null && g != null && b != null) {
                            color = Color(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
                        }
                        i += 4
                    }
                    if (color != null) s = if (c == 38) s.copy(fg = color) else s.copy(bg = color)
                }
                else -> Unit
            }
            i++
        }
        return s
    }

    internal fun color256(n: Int, theme: TerminalTheme): Color? = when (n) {
        in 0..15 -> theme.palette[n]
        in 16..231 -> {
            val v = n - 16
            fun level(x: Int) = if (x == 0) 0 else 55 + x * 40
            Color(level(v / 36), level((v / 6) % 6), level(v % 6))
        }
        in 232..255 -> {
            val g = 8 + (n - 232) * 10
            Color(g, g, g)
        }
        else -> null
    }
}
