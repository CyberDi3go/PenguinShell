/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class R21OledThemesTest {
 // los OLED que quedan (Green CRT + los 7 monocromáticos ).
    private val oled = listOf(
        TerminalThemes.Phosphor, TerminalThemes.Crimson, TerminalThemes.Electric, TerminalThemes.Matrix,
        TerminalThemes.Ice, TerminalThemes.Blaze, TerminalThemes.Toxic, TerminalThemes.Silver,
    )

    @Test fun fosforYLosNuevosTienenFondoNegroPuro() {
        val black = Color(0xFF000000)
        for (t in oled) {
            assertEquals(t.id, black, t.background)
            assertTrue("${t.id} foreground", ThemeContrast.ratio(t.foreground, t.background) >= 4.5)
            assertTrue("${t.id} prompt", ThemeContrast.ratio(t.prompt, t.background) >= 4.5)
            assertTrue("${t.id} cursor", ThemeContrast.ratio(t.cursor, t.background) >= 4.5)
            assertTrue("${t.id} suggestion", ThemeContrast.ratio(t.suggestion, t.background) >= 3.0)
        }
        assertEquals(Color(0xFF33FF33), TerminalThemes.Phosphor.foreground)
    }
}
