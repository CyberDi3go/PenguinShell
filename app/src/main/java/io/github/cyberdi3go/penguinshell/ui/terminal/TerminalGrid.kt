/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import kotlin.math.floor

/** rejilla del terminal (columnas que se pasan al pty = columnas que caben pintadas). */
object TerminalGrid {
 /** Caracteres medidos de una vez para obtener el avance fraccionario sin el redondeo de uno solo. */
    const val SAMPLE = 100

 /** Espera antes de mandar el tamaño al pty (LinuxProvider.setTerminalSize). */
    const val RESIZE_DEBOUNCE_MS = 100L

    fun advance(sampleWidthPx: Int): Float = (sampleWidthPx.toFloat() / SAMPLE).coerceAtLeast(0.5f)

 /** Columnas completas que caben; nunca 0 (si no hay ancho aún, 1). */
    fun columns(viewportPx: Int, advancePx: Float): Int {
        if (viewportPx <= 0 || advancePx <= 0f) return 1
 // Pequeña tolerancia para errores de coma flotante (p. ej. 39.9999 -> 40).
        return floor(viewportPx / advancePx + 1e-3f).toInt().coerceAtLeast(1)
    }
}
