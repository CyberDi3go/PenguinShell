/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** no reservar un inset IME residual; hueco inferior mínimo y constante; velo al apagar animaciones. */
class R36CoreTest {
    private fun src(rel: String) = File("src/main/java/io/github/cyberdi3go/penguinshell/$rel").readText()

    @Test fun noReservaImeSiElTecladoNoEstaVisible() {
        assertFalse(BottomInsetPolicy.reserveIme(false))
        assertTrue(BottomInsetPolicy.reserveIme(true))
 // Residuo típico al desbloquear: altura de IME sin teclado visible.
        assertEquals(0, BottomInsetPolicy.effectiveImeBottom(false, 400))
        assertEquals(400, BottomInsetPolicy.effectiveImeBottom(true, 400))
        assertEquals(0, BottomInsetPolicy.effectiveImeBottom(false, 0))
    }

    @Test fun huecoInferiorMinimoYConstanteSinSumarGestos() {
        assertEquals(12, BottomInsetPolicy.gapDp())
        assertEquals(BottomInsetPolicy.GAP_DP, BottomInsetPolicy.gapDp())
        val gap = src("ui/terminal/TerminalScreen.kt")
        assertFalse(gap.contains("systemGestures") && gap.substringAfter("fun BottomGap()").substringBefore("\n}").contains("systemGestures"))
 // BottomGap ya no consulta gestos ni IME.
        val body = gap.substringAfter("private fun BottomGap()").substringBefore("\n}")
        assertFalse(body.contains("systemGestures"))
        assertFalse(body.contains("navigationBars"))
        assertTrue(body.contains("BottomInsetPolicy.gapDp()"))
    }

    @Test fun teclasExtraSoloConTecladoVisible() {
        assertFalse(BottomInsetPolicy.showExtraKeys(false))
        assertTrue(BottomInsetPolicy.showExtraKeys(true))
        val ts = src("ui/terminal/TerminalScreen.kt")
        assertTrue(ts.contains("BottomInsetPolicy.showExtraKeys"))
        assertFalse(ts.contains("imeVisible || state.vtScreen"))
        val app = src("ui/TerminalApp.kt")
        assertTrue(app.contains("BottomInsetPolicy.reserveIme"))
        assertTrue(app.contains("isImeVisible"))
        assertTrue(src("MainActivity.kt").contains("requestApplyInsets"))
    }

    @Test fun veloSeApagaSiSeDesactivanLasAnimaciones() {
        val il = src("ui/terminal/InputLine.kt")
        assertTrue(il.contains("if (!fxAnim) { acceptVeil.snapTo(0f); return@LaunchedEffect }"))
    }
}
