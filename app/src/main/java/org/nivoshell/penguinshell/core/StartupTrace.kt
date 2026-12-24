/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * tiempo de arranque en frío medido en el propio dispositivo (solo en memoria; no se envía ni se
 * guarda). [mark] se llama en el primer fotograma de la actividad: proceso → primer dibujo. `doctor` lo muestra.
 */
object StartupTrace {
    @Volatile var firstFrameMs: Long? = null
        private set

 /** [sinceProcessStartMs] = uptime actual − `Process.getStartUptimeMillis()`. Solo cuenta la primera vez. */
    fun mark(sinceProcessStartMs: Long) {
        if (firstFrameMs == null && sinceProcessStartMs in 0..120_000) firstFrameMs = sinceProcessStartMs
    }

    fun line(): String = firstFrameMs?.let { "Arranque en frío: $it ms (del proceso a la primera imagen)" } ?: "Arranque en frío: sin medir (ya estaba en marcha)"
}
