/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

import org.nivoshell.penguinshell.api.LinuxPhase
import org.nivoshell.penguinshell.ui.components.HistorySwipeZone
import org.nivoshell.penguinshell.ui.linux.LocalLine

/**
 * en vertical, un toque único en la mitad derecha ejecuta la línea (como Intro),
 * sin abrir ni cerrar el teclado. Línea vacía, deslizamiento, programa en primer plano
 * o contraseña: no hace nada.
 */
object RightTapEnter {
    /** Until layout is known, never interpret an editor tap as Enter. */
    fun outsideEditor(y: Float, row: androidx.compose.ui.geometry.Rect?): Boolean =
        row != null && !row.isEmpty && (y < row.top || y > row.bottom)


    // Following the last line on an IME resize also marks the list as
    // scrolling. A clean release in the history half is independent of that
    // programmatic scroll. A drag, consumed link or cancelled touch never
    // reaches this stage. The editor keeps its own focus/selection behavior.
    internal fun dispatchTap(split: Boolean, x: Float, width: Float, outsideEditor: Boolean,
                             scrolling: Boolean, dragging: Boolean): Boolean =
        !outsideEditor || (!dragging && (!scrolling || HistorySwipeZone.isHistoryHalf(x, width, split)))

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
