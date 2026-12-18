/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import kotlinx.coroutines.sync.Mutex

/**
 * punto único del clear (doble toque, Ctrl+L y la orden `clear`). Serializado con
 * un [Mutex] (si ya hay uno en curso, el toque se descarta: como mucho una petición a la vez) y
 * con una ventana de [WINDOW_MS] en la que los toques repetidos se ignoran. Idempotente: quien
 * llama vacía el scrollback y el prompt lo pinta el estado, así que siempre queda uno solo.
 * Nunca envía nada a bash.
 */
class ClearGate(private val clock: () -> Long = System::currentTimeMillis) {
    private val mutex = Mutex()
    @Volatile private var lastAt = Long.MIN_VALUE / 2

 /** Ejecuta [clear] si no hay otro en curso ni se limpió hace menos de [WINDOW_MS]. true = se limpió. */
    fun request(clear: () -> Unit): Boolean {
        if (!mutex.tryLock()) return false
        try {
            val now = clock()
            if (now - lastAt < WINDOW_MS) return false
            lastAt = now
            clear()
            return true
        } finally {
            mutex.unlock()
        }
    }

    companion object {
        const val WINDOW_MS = 300L
    }
}
