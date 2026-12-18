/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * -d (§24.9): lo que VERÍA una terminal de [cols] columnas al recibir los bytes del eco de readline
 * (una línea, sin su salto final). Aplica `\r`, `\b`, `ESC[K`, `ESC[nA/B/C/D/G`, el salto de línea
 * automático al pasar del ancho (con el "wrap pendiente" de xterm, que readline fuerza con ` \r`) y
 * ignora el resto de secuencias (`ESC[?2004h/l`, OSC, colores). Devuelve las filas unidas y sin
 * espacios finales. Lógica pura; sirve para decidir si la primera línea de salida es el eco de la orden.
 */
object EchoLine {
    fun view(raw: String, cols: Int): String {
        val width = cols.coerceIn(2, 1000)
        val rows = ArrayList<StringBuilder>().apply { add(StringBuilder()) }
        var row = 0
        var col = 0
        var pending = false
        fun put(c: Char) {
            if (pending) { row++; col = 0; pending = false }
            while (rows.size <= row) rows.add(StringBuilder())
            val sb = rows[row]
            while (sb.length < col) sb.append(' ')
            if (col < sb.length) sb.setCharAt(col, c) else sb.append(c)
            if (col + 1 >= width) pending = true else col++
        }
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            when {
                c == '\u001b' -> {
                    i++
                    if (i >= raw.length) break
                    when (raw[i]) {
                        '[' -> {
                            var j = i + 1
                            while (j < raw.length && raw[j] in '\u0030'..'\u003f') j++
                            while (j < raw.length && raw[j] in '\u0020'..'\u002f') j++
                            if (j >= raw.length) { i = raw.length; continue }
                            val params = raw.substring(i + 1, j).filter { it.isDigit() || it == ';' }
                            val n = params.substringBefore(';').toIntOrNull()
                            when (raw[j]) {
                                'K' -> if (rows.size > row) {
                                    val sb = rows[row]
                                    when (n ?: 0) {
                                        0 -> if (col < sb.length) sb.setLength(col)
                                        1 -> for (k in 0..minOf(col, sb.length - 1)) sb.setCharAt(k, ' ')
                                        else -> sb.setLength(0)
                                    }
                                }
                                'A' -> { row = maxOf(0, row - (n ?: 1).coerceAtLeast(1)); pending = false }
                                'B' -> { row += (n ?: 1).coerceAtLeast(1); pending = false }
                                'C' -> { col = minOf(width - 1, col + (n ?: 1).coerceAtLeast(1)); pending = false }
                                'D' -> { col = maxOf(0, col - (n ?: 1).coerceAtLeast(1)); pending = false }
                                'G' -> { col = ((n ?: 1) - 1).coerceIn(0, width - 1); pending = false }
                            }
                            i = j
                        }
                        ']' -> {
                            var j = i + 1
                            while (j < raw.length && raw[j] != '\u0007' && !(raw[j] == '\u001b' && j + 1 < raw.length && raw[j + 1] == '\\')) j++
                            i = if (j < raw.length && raw[j] == '\u001b') j + 1 else j
                        }
                        '(', ')' -> i++
                        else -> Unit
                    }
                }
                c == '\r' -> { col = 0; pending = false }
                c == '\b' -> { if (col > 0) col--; pending = false }
                c == '\n' -> { row++; col = 0; pending = false }
                c == '\u0007' -> Unit
                c < ' ' && c != '\t' -> Unit
                else -> put(c)
            }
            i++
        }
        return rows.joinToString("") { it.toString() }.trimEnd()
    }
}
