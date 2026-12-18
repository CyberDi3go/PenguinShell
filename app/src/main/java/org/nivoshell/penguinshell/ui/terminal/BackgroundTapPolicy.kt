/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

/**
 * el doble toque en el fondo está reservado (ya no ejecuta `clear`).
 * El primer toque puede ser un toque normal (p. ej. Intro en la mitad derecha);
 * el segundo, si llega dentro del plazo, no debe repetir esa acción ni limpiar.
 */
object BackgroundTapPolicy {

    fun isDoubleTap(elapsedSinceLastUpMs: Long, distancePx: Float, timeoutMs: Long, slopPx: Float): Boolean =
        elapsedSinceLastUpMs in 0..timeoutMs && distancePx < slopPx * 4f

 /** El doble toque no tiene efecto: ni clear, ni paleta, ni un segundo Intro. */
    fun runReserved() {}
}

/**
 * Un toque solo se confirma al levantar el mismo dedo sin arrastre. Hay
 * pantallas que entregan el último movimiento junto con ACTION_UP. Si la
 * ventana cancela el gesto o desaparece el puntero, no se debe enviar Intro.
 */
internal enum class PressPhase {
    HELD, RELEASED, CANCELLED;

    companion object {
        fun of(pressed: Boolean?, pointers: Int, cancelled: Boolean, distancePx: Float, slopPx: Float): PressPhase =
            when {
                cancelled || pressed == null || pointers != 1 || distancePx !in 0f..slopPx -> CANCELLED
                pressed -> HELD
                else -> RELEASED
            }
    }
}
