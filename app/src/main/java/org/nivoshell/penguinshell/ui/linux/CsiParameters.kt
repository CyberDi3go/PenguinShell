/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

/**
 * Parámetros de una orden CSI. La rejilla reutiliza este búfer bajo su propio bloqueo.
 * Hasta 64 separadores pueden representar 65 campos vacíos, incluido el último.
 */
internal class CsiParameters {
    private val values = IntArray(MAX_CHARS + 1)
    private val joined = BooleanArray(MAX_CHARS + 1)
    var size = 0
        private set

    /** Un campo ausente o vacío vale cero. Cada orden aplica después su valor por defecto. */
    operator fun get(index: Int): Int = if (index in 0 until size) values[index] else 0

    /** El campo va detrás de «:», así que completa al anterior (`4:3`). */
    fun follows(index: Int): Boolean = index in 0 until size && joined[index]

    fun parse(text: CharSequence, start: Int) {
        size = 0
        var field = start
        for (i in start..minOf(text.length, MAX_CHARS)) {
            if (i == text.length || i == MAX_CHARS || text[i] == ';' || text[i] == ':') {
                joined[size] = field > start && text[field - 1] == ':'
                values[size++] = number(text, field, i)
                field = i + 1
            }
        }
    }

    // Mismo convenio que toIntOrNull seguido de coerceIn(0, 9999). Un signo
    // negativo, un campo mal formado o un desbordamiento de Int dan cero.
    private fun number(text: CharSequence, start: Int, end: Int): Int {
        var i = start
        if (i < end && text[i] == '+') i++
        var value = 0
        while (i < end) {
            val digit = text[i++] - '0'
            if (digit !in 0..9 || value > (Int.MAX_VALUE - digit) / 10) return 0
            value = value * 10 + digit
        }
        return minOf(value, 9999)
    }

    companion object {
        const val MAX_CHARS = 64
    }
}
