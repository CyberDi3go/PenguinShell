/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

/**
 * El portapapeles del IME y el menú nativo pueden insertar texto sin pasar
 * por el gesto de pegar. Editar el campo nunca equivale a pulsar Intro.
 */
internal object PromptInput {
    private fun separator(c: Char) =
        c < ' ' || c in '\u007f'..'\u009f' || c == '\u2028' || c == '\u2029'

    // Un espacio por cada unidad sustituida conserva los índices de selección
    // y composición del IME, incluso si hay texto después de la inserción.
    fun singleLine(text: String): String {
        val first = text.indexOfFirst { separator(it) }
        if (first < 0) return text
        return buildString(text.length) {
            append(text, 0, first)
            for (i in first until text.length) {
                val c = text[i]
                append(if (separator(c)) ' ' else c)
            }
        }
    }

    /** Reservar espacio para ver la coincidencia incluso con el zoom al máximo. */
    fun compactSearch(widthPx: Int, cellPx: Int): Boolean = widthPx / cellPx.coerceAtLeast(1) < 44
}
