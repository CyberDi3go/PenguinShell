/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.core.HapticPolicy.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** mantener para limpiar, tope del historial una vez, microanimaciones. */
class R31CoreTest {
    private val longMs = 500L

    @Test fun mantenerLimpiaAlUmbralConUnDedoQuieto() {
        assertTrue(HoldClear.CLEAR_MS in 2500L..3000L)
        assertTrue(HoldClear.shouldFire(HoldClear.CLEAR_MS, multi = false, moved = false, altScreen = false))
        assertFalse(HoldClear.shouldFire(HoldClear.CLEAR_MS - 1, multi = false, moved = false, altScreen = false))
    }

    @Test fun nadaEnPantallaCompletaNiConDosDedosNiAlMoverse() {
        assertFalse(HoldClear.enabled(altScreen = true))
        assertFalse(HoldClear.shouldFire(5000, multi = false, moved = false, altScreen = true))
        assertFalse(HoldClear.shouldFire(5000, multi = true, moved = false, altScreen = false)) // 2 dedos / pinch
        assertFalse(HoldClear.shouldFire(5000, multi = false, moved = true, altScreen = false)) // scroll / deslizar
    }

    @Test fun laPulsacionLargaDeSiempreSigueAlSoltarAntesDelUmbral() {
        assertEquals(HoldClear.Release.LONG_PRESS, HoldClear.onRelease(600, longMs, true, false, false))
        assertEquals(HoldClear.Release.LONG_PRESS, HoldClear.onRelease(HoldClear.CLEAR_MS - 1, longMs, true, false, false))
 // Pasado el umbral ya se limpió: no se copia ni se pega.
        assertEquals(HoldClear.Release.NONE, HoldClear.onRelease(HoldClear.CLEAR_MS, longMs, true, false, false))
 // Antes de la pulsación larga es un toque (lo trata el gesto normal).
        assertEquals(HoldClear.Release.NONE, HoldClear.onRelease(300, longMs, true, false, false))
 // gesture-hold none, o cancelado.
        assertEquals(HoldClear.Release.NONE, HoldClear.onRelease(900, longMs, false, false, false))
        assertEquals(HoldClear.Release.NONE, HoldClear.onRelease(900, longMs, true, true, false))
        assertEquals(HoldClear.Release.NONE, HoldClear.onRelease(900, longMs, true, false, true))
    }

    @Test fun elTopeDelHistorialSeAvisaUnaSolaVez() {
        val g = HapticPolicy.EdgeGate()
        assertTrue(g.pass(Kind.HistoryEdge))
        assertFalse(g.pass(Kind.HistoryEdge)) // flecha mantenida en el tope
        assertFalse(g.pass(Kind.HistoryEdge))
        assertTrue(g.pass(Kind.HistoryStep)) // el cursor se movió
        assertTrue(g.pass(Kind.HistoryEdge))
        g.reset()
        assertTrue(g.pass(Kind.HistoryEdge))
        assertTrue(g.pass(Kind.Execute))
    }

    @Test fun microanimacionesRespetanAnimOff() {
        assertEquals(0f, LineFx.bounceDp(up = true, anim = false), 0f)
        assertTrue(LineFx.bounceDp(up = true, anim = true) < 0f)
        assertTrue(LineFx.bounceDp(up = false, anim = true) > 0f)
        assertEquals(0, LineFx.themeFadeMs(anim = false))
        assertTrue(LineFx.themeFadeMs(anim = true) in 150..400)
    }

    @Test fun laAyudaDeGestosExplicaMantenerParaLimpiar() {
        val help = GestureHelp.text()
        assertTrue(help.contains("Hold one finger still for about 3 s"))
        assertTrue(help.contains("clears the screen"))
        assertFalse(help.lowercase().contains("ring"))
    }
}
