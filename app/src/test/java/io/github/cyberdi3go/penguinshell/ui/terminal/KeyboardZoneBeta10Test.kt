/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import io.github.cyberdi3go.penguinshell.ui.components.HistorySwipeZone
import io.github.cyberdi3go.penguinshell.ui.terminal.SoftKeyboardPolicy.TapAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardZoneR10Test {
    @Test fun tapIzquierdoOcultaDerechoNoHaceNada() {
        assertEquals(TapAction.HideKeyboard, SoftKeyboardPolicy.tapAction(true, 100f, 1000f, true))
        assertEquals(TapAction.Nothing, SoftKeyboardPolicy.tapAction(true, 900f, 1000f, true))
        assertEquals(TapAction.Nothing, SoftKeyboardPolicy.tapAction(true, 500f, 1000f, true))
    }

    @Test fun conTecladoCerradoCualquierTapoLoAbre() {
        assertEquals(TapAction.OpenKeyboard, SoftKeyboardPolicy.tapAction(true, 100f, 1000f, false))
 // el toque derecho en vertical no abre el teclado (ejecuta la línea).
        assertEquals(TapAction.Nothing, SoftKeyboardPolicy.tapAction(true, 900f, 1000f, false))
    }

    @Test fun enHorizontalComoAntes() {
        assertEquals(TapAction.OpenKeyboard, SoftKeyboardPolicy.tapAction(false, 100f, 2000f, true))
        assertEquals(TapAction.OpenKeyboard, SoftKeyboardPolicy.tapAction(false, 1900f, 2000f, true))
    }

    @Test fun deslizarNoOcultaElTecladoEnVertical() {
        assertFalse(SoftKeyboardPolicy.shouldDismissOnScroll(true))
        assertTrue(SoftKeyboardPolicy.shouldDismissOnScroll(false))
        assertTrue(SoftKeyboardPolicy.shouldDismissOnBack())
    }

    @Test fun elDedoVerticalSeReclamaDesdeElPrimerPixel() {
        assertTrue(HistorySwipeZone.claimsVertical(0f, 1f))
        assertTrue(HistorySwipeZone.claimsVertical(-2f, -8f))
        assertTrue(HistorySwipeZone.claimsVertical(1f, 3f))
        assertFalse(HistorySwipeZone.claimsVertical(8f, 2f))
 // en diagonal ya se reclama (antes hacía falta 1,5× de vertical).
        assertTrue(HistorySwipeZone.claimsVertical(5f, 6f))
        assertFalse(HistorySwipeZone.claimsVertical(0f, 0.2f))
    }
}
