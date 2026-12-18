/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.components

/**
 * Acciones configurables del fondo (`set gesture-tap2` y `set gesture-hold`):
 * clear, palette o none. Un valor desconocido no hace nada. El pánico no pasa por aquí.
 */
object BackgroundGestures {
 /** `copy` (por defecto) copia la línea de salida pulsada; la paleta pasa a 2 dedos y `palette`. */
    val VALUES = listOf("clear", "copy", "none")

    fun run(action: String, onClear: () -> Unit, onPalette: () -> Unit = {}, onCopy: () -> Unit = {}) {
        when (action) {
            "clear" -> onClear()
            "copy" -> onCopy()
            "palette" -> onPalette()
            else -> Unit
        }
    }

 /** Con none la pulsación larga se apaga: sin el retardo de la paleta. */
    fun longPressEnabled(action: String): Boolean = action == "clear" || action == "copy" || action == "palette"

 /** Siguiente valor al tocar la fila de ajustes. */
    fun next(action: String): String = VALUES[(VALUES.indexOf(action) + 1).mod(VALUES.size)]
}
