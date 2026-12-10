/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

/**
 * agrupa trozos de salida para no repintar la UI en cada lectura del pty.
 * Conserva como máximo [maxCompleted] líneas terminadas (el scrollback).
 */
object OutputBurst {
    const val THROTTLE_MS = 32L

    fun merge(prev: LineChunk?, next: LineChunk, maxCompleted: Int): LineChunk {
        if (next.cleared || prev == null) {
            return LineChunk(trim(next.completed, maxCompleted), next.current, next.cleared)
        }
 // un `clear` (CSI 2J) en un trozo anterior de la misma ráfaga sigue valiendo aunque
 // el trozo siguiente (p. ej. el prompt de bash) no lo traiga: antes se perdía y `clear` no limpiaba.
        return LineChunk(trim(prev.completed + next.completed, maxCompleted), next.current, prev.cleared)
    }

    fun shouldFlush(nowMs: Long, lastFlushMs: Long, throttleMs: Long = THROTTLE_MS): Boolean =
        lastFlushMs == 0L || nowMs - lastFlushMs >= throttleMs

    fun trim(lines: List<String>, maxCompleted: Int): List<String> =
        if (maxCompleted <= 0 || lines.size <= maxCompleted) lines
        else lines.subList(lines.size - maxCompleted, lines.size)
}

/**
 * la rejilla de pantalla completa (nano, vim, less, htop) se publica de borde FINAL:
 * se espera a un breve silencio del pty ([QUIET_MS]) —o a [MAX_WAIT_MS] como tope— y entonces
 * se pinta UN fotograma completo. Antes el primer trozo tras una pausa se pintaba
 * enseguida: un redibujado de nano (`ESC[2J` + filas, repartido en varias lecturas del pty)
 * se veía a medias, y eso era el parpadeo. Solo entrar o salir de la pantalla alternativa
 * se pinta enseguida (hay que montar/desmontar la rejilla).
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
