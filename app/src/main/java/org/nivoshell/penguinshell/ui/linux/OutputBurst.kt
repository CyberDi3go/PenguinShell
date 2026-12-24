/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

/**
 * Agrupa trozos de salida para no repintar la UI en cada lectura del pty.
 * Conserva como máximo [maxCompleted] líneas terminadas (el scrollback).
 */
object OutputBurst {
    const val THROTTLE_MS = 32L

    fun merge(prev: LineChunk?, next: LineChunk, maxCompleted: Int): LineChunk {
        val incoming = trim(next.completed, maxCompleted)
        if (next.cleared || prev == null) return next.copy(completed = incoming)

        // Conserva una orden de borrado anterior aunque después llegue solo el prompt.
        // Las actualizaciones del cursor o de una barra de progreso no añaden líneas.
        val previous = prev.completed
        val keep = if (maxCompleted <= 0) previous.size else minOf(previous.size, maxCompleted - incoming.size)
        val lines = when {
            keep == 0 -> incoming
            incoming.isEmpty() -> trim(previous, maxCompleted)
            else -> ArrayList<String>(keep + incoming.size).apply {
                addAll(previous.subList(previous.size - keep, previous.size))
                addAll(incoming)
            }
        }
        return LineChunk(lines, next.current, prev.cleared)
    }

    fun shouldFlush(nowMs: Long, lastFlushMs: Long, throttleMs: Long = THROTTLE_MS): Boolean =
        lastFlushMs == 0L || nowMs - lastFlushMs >= throttleMs

    /** Una vista subList mantendría vivas también las líneas descartadas durante toda la ráfaga. */
    fun trim(lines: List<String>, maxCompleted: Int): List<String> =
        if (maxCompleted <= 0 || lines.size <= maxCompleted) lines
        else lines.takeLast(maxCompleted)
}

/**
 * Espera [QUIET_MS] de silencio del pty antes de mostrar la rejilla, con un tope de [MAX_WAIT_MS].
 * Esto agrupa en un solo fotograma el borrado y las filas que nano envía en lecturas sucesivas.
 * La entrada y la salida de la pantalla alternativa se muestran de inmediato.
 */
object ScreenBurst {
    const val QUIET_MS = 8L
    const val MAX_WAIT_MS = 50L

    /** Entrar (antes no había rejilla) o salir (screen == null) no espera. */
    fun flushImmediately(enteringOrLeaving: Boolean): Boolean = enteringOrLeaving

    /** Cuánto falta para publicar: silencio de [QUIET_MS] desde el último trozo, con tope desde el primero. */
    fun delayFor(nowMs: Long, firstPendingMs: Long, lastChunkMs: Long): Long =
        minOf(QUIET_MS - (nowMs - lastChunkMs), MAX_WAIT_MS - (nowMs - firstPendingMs)).coerceAtLeast(0L)
}
