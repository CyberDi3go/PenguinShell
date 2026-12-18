/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

/**
 * decide cuándo cerrar la selección de texto (y el menú flotante del sistema)
 * para que no se quede pegada encima del terminal: al llegar salida nueva, al escribir, al hacer
 * scroll o al tocar fuera. Lógica pura (JVM).
 */
class SelectionGuard {
 /** Lo que se mira en cada composición. */
    data class Signals(
        val lineCount: Int,
        val lastLineId: Long,
        val text: String,
        val scrolling: Boolean,
    )

    private var last: Signals? = null

 /**
 * true si hay selección o menú visibles ([active]) y algo cambió desde la última vez
 * (salida nueva o texto distinto) o se está haciendo scroll. Siempre recuerda [now].
 */
    fun shouldDismiss(now: Signals, active: Boolean): Boolean {
        val prev = last
        last = now
        if (!active) return false
        if (now.scrolling) return true
        if (prev == null) return false
        return now.lineCount != prev.lineCount || now.lastLineId != prev.lastLineId || now.text != prev.text
    }

 /** Tocar fuera del campo: se cierra si hay algo abierto. */
    fun onTapOutside(active: Boolean): Boolean = active
}
