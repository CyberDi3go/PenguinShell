/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * Maquetación de texto al ancho real de la pantalla (en columnas). Lógica pura.
 * columns <= 0 significa «ancho desconocido»: no se parte nada.
 */
object TextLayout {
    /** Ancho mínimo de la columna derecha para poner dos columnas en la misma línea. */
    const val MIN_RIGHT = 16

    /** Parte por palabras; cada línea siguiente lleva [indent]. Palabras más largas que el ancho se cortan. */
    fun wrap(text: String, columns: Int, indent: String = ""): List<String> {
        if (columns <= 0 || text.length <= columns) return listOf(text)
        val out = ArrayList<String>()
        var line = StringBuilder()
        var prefix = ""
        val lead = text.takeWhile { it == ' ' }
        line.append(lead)
        for (raw in text.trim().split(Regex(" +"))) {
            var word = raw
            while (true) {
                val sep = if (line.length > prefix.length && line.isNotBlank()) 1 else 0
                if (line.length + sep + word.length <= columns) {
                    if (sep == 1) line.append(' ')
                    line.append(word)
                    break
                }
                if (line.isNotBlank()) {
                    out += line.toString().trimEnd()
                    prefix = indent.take(maxOf(0, columns - 1))
                    line = StringBuilder(prefix)
                    continue
                }
                // Palabra que no cabe ni sola: se corta.
                var room = maxOf(1, columns - line.length)
                // 1.2.8: no partir un emoji/carácter fuera del BMP por la mitad (pareja surrogate).
                if (room < word.length && Character.isHighSurrogate(word[room - 1])) room = if (room > 1) room - 1 else room + 1
                line.append(word.take(room))
                out += line.toString()
                prefix = indent.take(maxOf(0, columns - 1))
                line = StringBuilder(prefix)
                word = word.drop(room)
                if (word.isEmpty()) break
            }
        }
        if (line.isNotBlank()) out += line.toString().trimEnd()
        return out
    }

    /**
     * Fila de dos columnas: «  izquierda  derecha». Si cabe, la derecha va al lado y se parte con
     * sangría colgante; si la pantalla es estrecha, va debajo con 4 espacios.
     */
    fun row(left: String, right: String, leftWidth: Int, columns: Int, margin: String = "  "): List<String> {
        if (columns <= 0) return listOf("$margin${left.padEnd(leftWidth)}  $right".trimEnd())
        val start = margin.length + leftWidth + 2
        if (right.isEmpty()) return wrap("$margin$left", columns, margin)
        // Nunca se recorta un nombre: si no cabe en su columna, la derecha va debajo.
        if (left.length <= leftWidth && columns - start >= MIN_RIGHT) {
            val pad = " ".repeat(start)
            return wrap(right, columns - start).mapIndexed { i, r ->
                if (i == 0) "$margin${left.padEnd(leftWidth)}  $r" else "$pad$r"
            }
        }
        return wrap("$margin$left", columns, margin) + wrap("$margin    $right", columns, "$margin    ")
    }
}
