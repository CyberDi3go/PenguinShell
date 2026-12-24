/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

/**
 * salida de emergencia de la pantalla completa (nano, vim, less, htop). «Atrás» de Android
 * escala: 1.ª pulsación = Ctrl+C (SIGINT por el pty); 2.ª en menos de [windowMs] = SIGTERM al grupo en
 * primer plano; 3.ª = SIGKILL a ese grupo. Nunca a toda la sesión: la shell y proot no se tocan.
 * Pasado el plazo la cuenta vuelve a empezar. Lógica pura.
 */
class EmergencyBack(private val windowMs: Long = WINDOW_MS) {
    enum class Step { INTERRUPT, TERMINATE, KILL }

    private var count = 0
    private var last = 0L

    fun press(now: Long): Step {
        if (count == 0 || now - last > windowMs) count = 0
        count++
        last = now
        return when (count) {
            1 -> Step.INTERRUPT
            2 -> Step.TERMINATE
            else -> { count = 0; Step.KILL }
        }
    }

    companion object {
        const val WINDOW_MS = 2_000L
        const val SIGINT = 2
        const val SIGKILL = 9
        const val SIGTERM = 15
        const val NOTICE_INTERRUPT = "^C enviado · Atrás otra vez antes de 2 s: terminar"
        const val NOTICE_TERMINATE = "SIGTERM enviado al programa en marcha · Atrás otra vez: matarlo"
        const val NOTICE_KILL = "SIGKILL enviado al programa en marcha"
        const val NOTICE_NONE = "No hay ningún programa que parar (la shell no se toca)"
    }
}
