/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

/**
 * teclado por toque, scroll y «atrás»; la línea conserva el foco al ocultarlo.
 * el teclado está oculto por defecto (nunca se abre solo al arrancar, al volver
 * o tras una orden). En vertical, un toque en la mitad izquierda lo muestra u oculta;
 * la derecha no lo mueve. «Atrás» lo oculta.
 * al volver de otra app el sistema no debe reabrir el IME porque la línea
 * conserva el foco: `stateAlwaysHidden` y ocultar en resume/onNewIntent.
 */
object SoftKeyboardPolicy {

 /** Eventos que, por sí solos, abren el teclado. */
    enum class AutoEvent { Start, Resume, ScreenChange, SessionChange, DialogEnd }

 /** Espera tras recuperar el foco de ventana antes de pedir el IME (el sistema lo ignora si llega antes). */
    const val AUTO_OPEN_DELAY_MS: Long = 120L

    fun shouldOpenAutomatically(event: AutoEvent): Boolean = false

 /** al volver (onResume, Home/onNewIntent) el teclado debe ocultarse, no restaurarse. */
    fun shouldHideOnReturn(): Boolean = true

 /** Valor de `android:windowSoftInputMode`: redimensionar y no mostrar el IME al ganar foco. */
    const val WINDOW_SOFT_INPUT_MODE = "adjustResize|stateAlwaysHidden"

 /**
 * Apertura automática: no la hay (el teclado solo sale con un toque).
 * El ajuste `keyboard auto` y las condiciones de foco se conservan por si se reactiva.
 */
    fun autoOpenAllowed(
        event: AutoEvent,
        terminalOnTop: Boolean,
        windowFocused: Boolean,
        passwordPending: Boolean,
 /** `set keyboard auto on|off` (TerminalSettings.keyboardAuto). Solo afecta a la apertura automática, no al toque. */
        keyboardAuto: Boolean = true,
    ): Boolean = keyboardAuto && shouldOpenAutomatically(event) && terminalOnTop && windowFocused && !passwordPending

 /** Tocar la salida, la rejilla o la línea abre el teclado. */
    fun shouldOpenOnTapTerminal(): Boolean = true

    fun shouldDismissOnScroll(): Boolean = true

 /** en vertical (mitades) el teclado no se oculta al deslizar; solo con un toque a la izquierda o «atrás». */
    fun shouldDismissOnScroll(splitHalves: Boolean): Boolean = !splitHalves

 /** Qué hace un toque en la zona del terminal. */
    enum class TapAction { OpenKeyboard, HideKeyboard, Nothing }

 /**
 * en vertical, un toque en la mitad izquierda oculta el teclado si está abierto; en la
 * derecha lo deja como está. Con el teclado cerrado, un toque a la izquierda lo abre.
 * el toque derecho en vertical no abre ni cierra el teclado (ejecuta la línea si toca).
 * En horizontal, como antes.
 */
 /**
 * en pantalla completa (nano, vim…) el toque de la rejilla solo abre el
 * teclado (`onCleanTap`). El toque del padre ([tapAction] / Intro a la derecha) no actúa:
 * en vertical, con el teclado abierto, la mitad izquierda cerraría el teclado al tocar nano.
 */
    fun outputTapActs(inFullScreen: Boolean): Boolean = !inFullScreen

    fun tapAction(
        splitHalves: Boolean,
        x: Float,
        width: Float,
        imeVisible: Boolean,
        inFullScreen: Boolean = false,
    ): TapAction {
        if (!outputTapActs(inFullScreen)) return TapAction.Nothing
        return when {
            splitHalves && io.github.cyberdi3go.penguinshell.ui.components.HistorySwipeZone.isHistoryHalf(x, width, true) -> TapAction.Nothing
            !imeVisible -> TapAction.OpenKeyboard
            !splitHalves -> TapAction.OpenKeyboard
            else -> TapAction.HideKeyboard
        }
    }

 /** ocultar el teclado (scroll o «atrás») ya no quita el foco de la línea. */
    fun hideClearsFocus(): Boolean = false

 /**
 * Un toque en la salida es un toque en el terminal y abre el teclado;
 * ya no se oculta «al tocar fuera de la línea».
 */
    fun shouldDismissOnTapOutside(): Boolean = false

    fun shouldDismissOnBack(): Boolean = true

 /** Cómo abrir el teclado según el estado del foco: nunca depende de un solo intento. */
    enum class OpenStep { ShowOnly, FocusThenShow }

 /** Si tras esta espera el IME no se ve, se reintenta con foco nuevo y showSoftInput. */
    const val SHOW_RETRY_MS: Long = 250L

    fun shouldRetryShow(imeVisible: Boolean): Boolean = !imeVisible

    fun openSteps(inputFocused: Boolean): OpenStep =
        if (inputFocused) OpenStep.ShowOnly else OpenStep.FocusThenShow

 /**
 * Un toque sigue siendo toque aunque un hijo consuma el evento, mientras el dedo no
 * pase del umbral de arrastre (antes cualquier consumo lo anulaba y no salía el teclado).
 */
    fun isTap(distancePx: Float, touchSlopPx: Float, multiTouch: Boolean): Boolean =
        !multiTouch && distancePx <= touchSlopPx

 /**
 * El EditText de contraseña F1 solo pide foco (y con él el teclado) si el flujo
 * está activo y el usuario lo toca o el diálogo lo exige. Nunca al volver.
 */
    fun passwordMayRequestFocus(
        flowActive: Boolean,
        userTappedOrDialogRequires: Boolean,
        resume: Boolean = false,
    ): Boolean = flowActive && userTappedOrDialogRequires && !resume
}
