/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import io.github.cyberdi3go.penguinshell.ui.terminal.SoftKeyboardPolicy.TapAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class KeyboardHiddenR17Test {
    @Test fun arrancaOculto() {
        SoftKeyboardPolicy.AutoEvent.entries.forEach {
            assertFalse(SoftKeyboardPolicy.shouldOpenAutomatically(it))
            assertFalse(SoftKeyboardPolicy.autoOpenAllowed(it, true, true, false, keyboardAuto = true))
        }
    }

    @Test fun toqueIzquierdoMuestra() {
        assertEquals(TapAction.OpenKeyboard, SoftKeyboardPolicy.tapAction(true, 100f, 1000f, false))
    }

    @Test fun toqueIzquierdoOculta() {
        assertEquals(TapAction.HideKeyboard, SoftKeyboardPolicy.tapAction(true, 100f, 1000f, true))
    }

    @Test fun derechaNoCambiaTeclado() {
        assertEquals(TapAction.Nothing, SoftKeyboardPolicy.tapAction(true, 900f, 1000f, false))
        assertEquals(TapAction.Nothing, SoftKeyboardPolicy.tapAction(true, 900f, 1000f, true))
        assertEquals(TapAction.Nothing, SoftKeyboardPolicy.tapAction(true, 500f, 1000f, true))
    }
}
