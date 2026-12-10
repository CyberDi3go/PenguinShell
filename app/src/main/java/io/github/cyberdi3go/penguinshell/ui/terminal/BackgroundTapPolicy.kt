/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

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
