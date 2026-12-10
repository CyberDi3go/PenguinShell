/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * cuándo se para Linux por inactividad. Lógica pura (el reloj y el recuento de
 * procesos los da quien llama). Nunca se para con una orden en marcha, con una shell sin marca
 * válida, con el usuario escribiendo ni con ningún otro proceso vivo (en segundo plano, `nohup`,
 * demonios huérfanos…).
 */
object IdlePolicy {
    const val DEFAULT_MINUTES = 5
    const val MIN_MINUTES = 1
    const val MAX_MINUTES = 30
 /** Tras la última tecla, margen en el que se considera que el usuario sigue escribiendo. */
    const val TYPING_GRACE_MS = 10_000L

    data class Snapshot(
        val nowMs: Long,
 /** Última entrada del usuario (orden, tecla, TAB) o fin de la última orden. */
        val lastActivityMs: Long,
        val lastTypingMs: Long,
        val idleMinutes: Int,
 /** La shell activa (usuario o root) está en su prompt con marca de nonce válida. */
        val shellFree: Boolean,
 /** Procesos vivos de nuestro UID que no son la app, proot ni las shells conocidas. */
        val extraProcesses: Int,
 /** Hay algo a medias (consulta de TAB, `sudo -i` esperando, eco oculto, parada en curso). */
        val pendingWork: Boolean = false,
    )

    fun shouldStop(s: Snapshot): Boolean {
        if (!s.shellFree || s.pendingWork || s.extraProcesses != 0) return false
        if (s.nowMs - s.lastTypingMs < TYPING_GRACE_MS) return false
        return s.nowMs - s.lastActivityMs >= clamp(s.idleMinutes) * 60_000L
    }

    fun clamp(minutes: Int): Int = minutes.coerceIn(MIN_MINUTES, MAX_MINUTES)

 /** `set linux idle <n>`: el número si es un entero de 1 a 30; si no, null. */
    fun parse(value: String): Int? = value.trim().takeIf { it.length in 1..2 && it.all(Char::isDigit) }
        ?.toInt()?.takeIf { it in MIN_MINUTES..MAX_MINUTES }
}
