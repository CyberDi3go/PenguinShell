/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import io.github.cyberdi3go.penguinshell.ui.terminal.SoftKeyboardPolicy.TapAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class KeyboardResumeR19Test {
    @Test fun alVolverDeUnaAppElTecladoSeOculta() {
        assertTrue(SoftKeyboardPolicy.shouldHideOnReturn())
        SoftKeyboardPolicy.AutoEvent.entries.forEach {
            assertFalse(SoftKeyboardPolicy.shouldOpenAutomatically(it))
            assertFalse(SoftKeyboardPolicy.autoOpenAllowed(it, true, true, false, keyboardAuto = true))
        }
        assertEquals("adjustResize|stateAlwaysHidden", SoftKeyboardPolicy.WINDOW_SOFT_INPUT_MODE)
        val manifest = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml"))
            .firstOrNull { it.isFile }?.readText().orEmpty()
        assertTrue(manifest.contains("android:windowSoftInputMode=\"${SoftKeyboardPolicy.WINDOW_SOFT_INPUT_MODE}\""))
        assertFalse(manifest.contains("stateVisible") || manifest.contains("stateAlwaysVisible"))
    }

    @Test fun onNewIntentHomeTambienOcultaYElToqueIzquierdoSigueAbriendo() {
        assertTrue(SoftKeyboardPolicy.shouldHideOnReturn())
        assertEquals(TapAction.OpenKeyboard, SoftKeyboardPolicy.tapAction(true, 100f, 1000f, false))
        assertEquals(TapAction.HideKeyboard, SoftKeyboardPolicy.tapAction(true, 100f, 1000f, true))
        assertEquals(TapAction.Nothing, SoftKeyboardPolicy.tapAction(true, 900f, 1000f, false))
    }
}
