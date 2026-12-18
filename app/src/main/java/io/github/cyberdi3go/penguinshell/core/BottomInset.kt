/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * política del hueco inferior y del inset IME. Lógica pura (se prueba en JVM).
 *
 * Causa del hueco de ~10 % bajo el prompt tras desbloquear: la raíz reservaba siempre
 * `WindowInsets.ime` (aunque el teclado no estuviera visible: inset residual) y [BottomGap]
 * sumaba `systemGestures` encima de la barra de navegación ya aplicada.
 */
object BottomInsetPolicy {
 /** Hueco inferior intencional, mínimo y constante (dp). No depende de gestos ni del IME. */
    const val GAP_DP = 12

 /** Reservar el inset IME en la raíz solo si el teclado está realmente visible. */
    fun reserveIme(imeVisible: Boolean): Boolean = imeVisible

 /**
 * Altura efectiva del inset IME a aplicar (px). Un residuo (altura > 0 con el teclado oculto,
 * típico al desbloquear) se ignora.
 */
    fun effectiveImeBottom(imeVisible: Boolean, imeBottomPx: Int): Int =
        if (imeVisible) imeBottomPx.coerceAtLeast(0) else 0

 /** Hueco bajo el prompt, una vez aplicada la barra de navegación en la raíz. */
    fun gapDp(): Int = GAP_DP

 /** La fila de teclas extra solo con el teclado visible. */
    fun showExtraKeys(imeVisible: Boolean): Boolean = imeVisible
}
