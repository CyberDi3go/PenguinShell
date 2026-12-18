/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import io.github.cyberdi3go.penguinshell.api.LinuxPhase
import io.github.cyberdi3go.penguinshell.ui.components.HistorySwipeZone
import io.github.cyberdi3go.penguinshell.ui.linux.LocalLine

/**
 * en vertical, un toque único en la mitad derecha ejecuta la línea (como Intro),
 * sin abrir ni cerrar el teclado. Línea vacía, deslizamiento, programa en primer plano
 * o contraseña: no hace nada.
 */
object RightTapEnter {

 /** ¿La línea espera una orden (prompt libre), y no un programa, vim/less o contraseña? */
    fun atPrompt(
        sessionOpen: Boolean,
        phase: LinuxPhase,
        fullScreen: Boolean,
        password: Boolean,
        confirmPending: Boolean = false,
        searching: Boolean = false,
    ): Boolean = !confirmPending && !searching && (
        if (!sessionOpen) !fullScreen && !password
        else LocalLine.owns(sessionOpen, phase, fullScreen, password)
    )

 /**
 * Un toque (no arrastre, no multi-dedo) en la mitad derecha, en vertical, con texto
 * y la shell en el prompt: se ejecuta como Intro.
 */
    fun shouldExecute(
        splitHalves: Boolean,
        x: Float,
        width: Float,
        lineBlank: Boolean,
        atPrompt: Boolean,
        distancePx: Float = 0f,
        touchSlopPx: Float = Float.MAX_VALUE,
        multiTouch: Boolean = false,
    ): Boolean = splitHalves &&
        HistorySwipeZone.isHistoryHalf(x, width, true) &&
        !lineBlank &&
        atPrompt &&
        SoftKeyboardPolicy.isTap(distancePx, touchSlopPx, multiTouch)
}
