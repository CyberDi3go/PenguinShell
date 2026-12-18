/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

import org.nivoshell.penguinshell.api.LinuxPhase
import org.nivoshell.penguinshell.ui.terminal.SoftKeyboardPolicy.TapAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RightTapEnterR16Test {
    @Test fun editorAndUnknownBoundsNeverSubmit() {
        val row = androidx.compose.ui.geometry.Rect(0f, 304f, 712f, 443f)
        assertFalse(RightTapEnter.outsideEditor(339f, null))
        assertFalse(RightTapEnter.outsideEditor(339f, androidx.compose.ui.geometry.Rect.Zero))
        for (y in listOf(304f, 339f, 410f, 443f)) assertFalse(RightTapEnter.outsideEditor(y, row))
        assertTrue(RightTapEnter.outsideEditor(280f, row))
        assertTrue(RightTapEnter.outsideEditor(460f, row))
    }

    private val w = 1000f
    private val slop = 16f
    private fun prompt(phase: LinuxPhase = LinuxPhase.FREE, session: Boolean = true, full: Boolean = false, pass: Boolean = false) =
        RightTapEnter.atPrompt(session, phase, full, pass)

    private fun exec(
        x: Float = 900f,
        split: Boolean = true,
        blank: Boolean = false,
        atPrompt: Boolean = prompt(),
        dist: Float = 0f,
        multi: Boolean = false,
    ) = RightTapEnter.shouldExecute(split, x, w, blank, atPrompt, dist, slop, multi)

    @Test fun toqueDerechoEjecuta() {
        assertTrue(exec())
        assertTrue(exec(atPrompt = prompt(session = false)))
        assertEquals(TapAction.Nothing, SoftKeyboardPolicy.tapAction(true, 900f, w, true))
        assertEquals(TapAction.Nothing, SoftKeyboardPolicy.tapAction(true, 900f, w, false))
    }

    @Test fun vacioNoHaceNada() {
        assertFalse(exec(blank = true))
    }

    @Test fun swipeNoEjecuta() {
        assertFalse(exec(dist = slop + 1f))
        assertFalse(exec(multi = true))
    }

    @Test fun programaEnPrimerPlanoNoRecibeIntro() {
        assertFalse(exec(atPrompt = prompt(LinuxPhase.BUSY)))
        assertFalse(exec(atPrompt = prompt(full = true)))
        assertFalse(exec(atPrompt = prompt(pass = true)))
        assertFalse(RightTapEnter.atPrompt(true, LinuxPhase.FREE, false, false, confirmPending = true))
    }

    @Test fun izquierdaSinCambios() {
        assertFalse(exec(x = 100f))
        assertEquals(TapAction.HideKeyboard, SoftKeyboardPolicy.tapAction(true, 100f, w, true))
        assertEquals(TapAction.OpenKeyboard, SoftKeyboardPolicy.tapAction(true, 100f, w, false))
        assertFalse(exec(split = false, x = 1900f))
        assertEquals(TapAction.OpenKeyboard, SoftKeyboardPolicy.tapAction(false, 1900f, 2000f, true))
    }
}
