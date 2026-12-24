/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** sin anillo, autocompletado animado solo en lo añadido, clear con desvanecimiento, paneles. */
class R33CoreTest {
    private fun src(rel: String) = File("src/main/java/org/nivoshell/penguinshell/$rel").readText()

    @Test fun elAnilloHaDesaparecidoDelCodigoYDeLaAyuda() {
        val ui = src("ui/terminal/TerminalScreen.kt") + src("ui/components/MinimalGestures.kt") + src("core/HoldClear.kt")
        for (w in listOf("HoldRing", "holdRing", "holdProgress", "onHoldArmed", "onHoldEnd", "ringVisible", "displayedProgress", "drawArc")) {
            assertFalse("queda $w", ui.contains(w))
        }
        assertFalse(GestureHelp.text().lowercase().contains("ring"))
        assertFalse(GestureHelp.start().joinToString(" ").lowercase().contains("ring"))
 // El umbral y la vibración al completar se mantienen.
        assertEquals(2800L, HoldClear.CLEAR_MS)
        assertTrue(HoldClear.shouldFire(HoldClear.CLEAR_MS, multi = false, moved = false, altScreen = false))
        assertTrue(src("ui/TerminalViewModel.kt").contains("fun holdClear()"))
    }

    @Test fun panelesConUnFundidoCortoYSoloUnPocoDeProfundidad() {
        assertTrue(PanelFx.ENTER_MS in 150..250)
        assertEquals(0, PanelFx.enterMs(false))
        assertEquals(0, PanelFx.exitMs(false))
        val app = src("ui/TerminalApp.kt")
        assertFalse(app.contains("slideIn") || app.contains("slideOut") || app.contains("expandIn"))
        assertTrue(app.contains("if (anim) fadeIn") && app.contains("if (anim) fadeOut"))
    }

    @Test fun sinBlurNiSombrasNiBuclesInfinitos() {
        val all = // El parpadeo del cursor (InputLine) es anterior y no se toca: se comprueba lo nuevo.
        listOf("ui/terminal/TerminalScreen.kt", "ui/TerminalApp.kt", "core/HoldClear.kt")
            .joinToString("\n") { src(it) }
        assertFalse(all.contains("rememberInfiniteTransition"))
        assertFalse(all.contains("RepeatMode"))
        assertFalse(all.contains("Modifier.blur") || all.contains(".blur("))
    }
}
