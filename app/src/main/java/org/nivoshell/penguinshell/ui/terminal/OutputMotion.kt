// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.terminal

/** Cálculos independientes del tamaño del historial completo. */
internal object OutputMotion {
    // Repetir una línea al cambiar de página ayuda a conservar la referencia.
    fun pageStep(viewport: Int, line: Int, up: Boolean): Float {
        if (viewport <= 0) return 0f
        val step = if (line in 1 until viewport) viewport - line else viewport
        return if (up) -step.toFloat() else step.toFloat()
    }
}
