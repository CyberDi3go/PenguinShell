// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.terminal

import org.nivoshell.penguinshell.ui.TermLine

/** Cálculos independientes del tamaño del historial completo. */
internal object OutputMotion {
    private const val FADE_LIMIT = 200

    // Cada bloque se añade entero de una vez. Los bloques 0 son la salida
    // continua del PTY y no llevan animación ni necesitan un recorrido.
    fun latestFadeBlock(lines: List<TermLine>, initialLastId: Long): Long {
        val last = lines.lastOrNull() ?: return 0
        if (last.blockId == 0L || last.id <= initialLastId) return 0
        val limit = lines.lastIndex - FADE_LIMIT
        return if (limit >= 0 && lines[limit].blockId == last.blockId) 0 else last.blockId
    }

    // Repetir una línea al cambiar de página ayuda a conservar la referencia.
    fun pageStep(viewport: Int, line: Int, up: Boolean): Float {
        if (viewport <= 0) return 0f
        val step = if (line in 1 until viewport) viewport - line else viewport
        return if (up) -step.toFloat() else step.toFloat()
    }
}
