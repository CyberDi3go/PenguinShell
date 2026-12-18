/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** el teclado no se abre solo; el toque izquierdo sí lo muestra. */
class SoftKeyboardPolicyTest {

    private val ev = SoftKeyboardPolicy.AutoEvent.entries

    @Test fun neverOpensAutomatically() {
        ev.forEach { assertFalse("must stay hidden on $it", SoftKeyboardPolicy.shouldOpenAutomatically(it)) }
    }

    @Test fun autoOpenOnlyWithTerminalOnTopFocusedWindowAndNoPassword() {
        ev.forEach { e ->
 // aunque el terminal esté delante, no se abre solo.
            assertFalse(SoftKeyboardPolicy.autoOpenAllowed(e, terminalOnTop = true, windowFocused = true, passwordPending = false))
            assertFalse(SoftKeyboardPolicy.autoOpenAllowed(e, terminalOnTop = false, windowFocused = true, passwordPending = false))
            assertFalse(SoftKeyboardPolicy.autoOpenAllowed(e, terminalOnTop = true, windowFocused = false, passwordPending = false))
            assertFalse(SoftKeyboardPolicy.autoOpenAllowed(e, terminalOnTop = true, windowFocused = true, passwordPending = true))
        }
    }

    @Test fun opensOnTapTerminalAndHidingKeepsFocus() {
        assertTrue(SoftKeyboardPolicy.shouldOpenOnTapTerminal())
        assertFalse(SoftKeyboardPolicy.shouldDismissOnTapOutside())
        assertTrue(SoftKeyboardPolicy.shouldDismissOnScroll())
        assertTrue(SoftKeyboardPolicy.shouldDismissOnBack())
        assertFalse(SoftKeyboardPolicy.hideClearsFocus())
    }

    @Test fun openStepsDependOnFocus() {
        assertEquals(SoftKeyboardPolicy.OpenStep.ShowOnly, SoftKeyboardPolicy.openSteps(inputFocused = true))
        assertEquals(SoftKeyboardPolicy.OpenStep.FocusThenShow, SoftKeyboardPolicy.openSteps(inputFocused = false))
    }

    @Test fun consumedButStillWithinSlopIsATap() {
        assertTrue(SoftKeyboardPolicy.isTap(distancePx = 0f, touchSlopPx = 18f, multiTouch = false))
        assertTrue(SoftKeyboardPolicy.isTap(distancePx = 18f, touchSlopPx = 18f, multiTouch = false))
        assertFalse(SoftKeyboardPolicy.isTap(distancePx = 18.5f, touchSlopPx = 18f, multiTouch = false))
        assertFalse(SoftKeyboardPolicy.isTap(distancePx = 0f, touchSlopPx = 18f, multiTouch = true))
    }

    @Test fun autoOpenDelayIsShort() {
        assertTrue(SoftKeyboardPolicy.AUTO_OPEN_DELAY_MS in 50L..300L)
    }

    @Test fun passwordFocusOnlyWhenFlowNeedsItNotOnResume() {
        assertTrue(SoftKeyboardPolicy.passwordMayRequestFocus(flowActive = true, userTappedOrDialogRequires = true))
        assertFalse(SoftKeyboardPolicy.passwordMayRequestFocus(flowActive = true, userTappedOrDialogRequires = false))
        assertFalse(SoftKeyboardPolicy.passwordMayRequestFocus(flowActive = false, userTappedOrDialogRequires = true))
        assertFalse(
            SoftKeyboardPolicy.passwordMayRequestFocus(
                flowActive = true,
                userTappedOrDialogRequires = true,
                resume = true,
            ),
        )
    }

    @Test fun retriesOnlyWhenImeDidNotShow() {
        assertTrue(SoftKeyboardPolicy.shouldRetryShow(imeVisible = false))
        assertFalse(SoftKeyboardPolicy.shouldRetryShow(imeVisible = true))
        assertTrue(SoftKeyboardPolicy.SHOW_RETRY_MS in 100L..500L)
    }

    @Test fun passwordTapCountsAsUserRequest() {
        val tick = 1
        assertTrue(SoftKeyboardPolicy.passwordMayRequestFocus(flowActive = true, userTappedOrDialogRequires = tick > 0))
    }

    @Test fun keyboardAutoOffOnlyStopsAutomaticOpening() {
        assertFalse(
            SoftKeyboardPolicy.autoOpenAllowed(
                SoftKeyboardPolicy.AutoEvent.Start, terminalOnTop = true, windowFocused = true,
                passwordPending = false, keyboardAuto = false,
            ),
        )
        assertFalse(
            SoftKeyboardPolicy.autoOpenAllowed(
                SoftKeyboardPolicy.AutoEvent.Start, terminalOnTop = true, windowFocused = true,
                passwordPending = false, keyboardAuto = true,
            ),
        )
 // El toque abre siempre, aunque el ajuste esté en off.
        assertTrue(SoftKeyboardPolicy.shouldOpenOnTapTerminal())
    }

 /** tocar nano no cierra el teclado; eso lo abre solo el toque limpio de la rejilla. */
    @Test fun enPantallaCompletaElToqueDelPadreNoCierraElTeclado() {
        assertFalse(SoftKeyboardPolicy.outputTapActs(inFullScreen = true))
        assertTrue(SoftKeyboardPolicy.outputTapActs(inFullScreen = false))
        val w = 1080f
        val left = 100f
        val right = 900f
 // Vertical, teclado abierto, mitad izquierda: en la salida normal ocultaría el IME.
        assertEquals(
            SoftKeyboardPolicy.TapAction.HideKeyboard,
            SoftKeyboardPolicy.tapAction(splitHalves = true, x = left, width = w, imeVisible = true, inFullScreen = false),
        )
 // En nano/vim el padre no actúa (ni oculta, ni abre, ni ejecuta).
        for (x in listOf(left, right, w / 2)) {
            for (ime in listOf(true, false)) {
                assertEquals(
                    "x=$x ime=$ime",
                    SoftKeyboardPolicy.TapAction.Nothing,
                    SoftKeyboardPolicy.tapAction(splitHalves = true, x = x, width = w, imeVisible = ime, inFullScreen = true),
                )
            }
        }
        assertEquals(
            SoftKeyboardPolicy.TapAction.Nothing,
            SoftKeyboardPolicy.tapAction(splitHalves = false, x = left, width = w, imeVisible = true, inFullScreen = true),
        )
    }
}
