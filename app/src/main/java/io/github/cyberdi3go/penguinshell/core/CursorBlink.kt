/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import androidx.compose.animation.core.CubicBezierEasing

/**
 * parpadeo del cursor como fundido suave (no encendido/apagado). Visible la mayor parte del
 * ciclo, se apaga y se enciende con una curva estándar de 240 ms. Solo fase de dibujo.
 */
object CursorBlink {
    const val PERIOD_MS = 1100
    const val HOLD_ON_MS = 520
    const val OFF_AT_MS = 760
    const val HOLD_OFF_MS = 860
    val FADE = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

 /** halo del cursor (solo fondos negros puros): 2 dp alrededor y 14 % de opacidad. */
    const val GLOW_DP = 2f
    const val GLOW_ALPHA = 0.14f
    fun glows(backgroundLuminance: Float): Boolean = backgroundLuminance < 0.005f

    fun fadeOutMs(): Int = OFF_AT_MS - HOLD_ON_MS
    fun fadeInMs(): Int = PERIOD_MS - HOLD_OFF_MS
}
