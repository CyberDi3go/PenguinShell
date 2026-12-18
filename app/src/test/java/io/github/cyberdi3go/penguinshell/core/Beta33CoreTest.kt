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

/** sin anillo, autocompletado animado solo en lo añadido, clear con desvanecimiento, paneles. */
class R33CoreTest {
    private fun src(rel: String) = File("src/main/java/io/github/cyberdi3go/penguinshell/$rel").readText()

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

    @Test fun autocompletarAnimaSoloLoAnadido() {
        assertEquals(2, AcceptFx.fromIndex("gi", "git "))
        assertEquals(0, AcceptFx.fromIndex("wha", "WhatsApp")) // distinto caso: todo cambia
        assertEquals(8, AcceptFx.fromIndex("WhatsApp", "WhatsApp"))
        assertTrue(AcceptFx.applies(2, 4, password = false))
        assertFalse(AcceptFx.applies(4, 4, false)) // nada añadido
        assertFalse(AcceptFx.applies(2, 4, password = true))
    }

    @Test fun autocompletarDuraEntre150Y220msYRespetaAnimOff() {
        assertTrue(AcceptFx.MS in 150..220)
        assertEquals(AcceptFx.MS, AcceptFx.durationMs(true))
        assertEquals(0, AcceptFx.durationMs(false))
        assertTrue(AcceptFx.veilAlpha(0f) > 0.5f) // arranca casi cubierto
        assertEquals(0f, AcceptFx.veilAlpha(1f), 0f) // termina sin velo
    }

    @Test fun clearSoloAnimaSiProcede() {
        assertTrue(ClearFx.MS in 220..300)
        assertTrue(ClearFx.shouldAnimate(anim = true, systemAnim = true, altScreen = false, hasLines = true))
        assertFalse(ClearFx.shouldAnimate(false, true, false, true)) // set anim off
        assertFalse(ClearFx.shouldAnimate(true, false, false, true)) // animaciones del sistema apagadas
        assertFalse(ClearFx.shouldAnimate(true, true, true, true)) // alt-screen: nada
        assertFalse(ClearFx.shouldAnimate(true, true, false, false)) // nada que limpiar
    }

    @Test fun clearSinAnimacionLimpiaAlMomento() {
        var cleared = 0; var fading = false
        val f = ClearFader({ cleared++ }, { fading = it })
        assertFalse(f.request(animate = false))
        assertEquals(1, cleared); assertFalse(fading)
    }

    @Test fun clearAnimadoSeCompletaUnaVezYUnaLineaNuevaLoAdelanta() {
        var cleared = 0; var fading = false
        val f = ClearFader({ cleared++ }, { fading = it })
        assertTrue(f.request(animate = true))
        assertTrue(fading); assertEquals(0, cleared) // aún no se ha vaciado
        assertTrue(f.request(animate = true)) // otro clear a la vez: sigue el mismo
        f.flush() // llega una línea nueva: no se retrasa
        assertEquals(1, cleared); assertFalse(fading)
        f.complete() // el temporizador llega tarde: no limpia dos veces
        assertEquals(1, cleared)
        assertFalse(f.pending)
    }

    @Test fun clearNoTocaLaPantallaCompletaNiLaLogicaDelGate() {
        val vm = src("ui/TerminalViewModel.kt")
        assertTrue(vm.contains("altScreen = vtScreen != null"))
        assertTrue(vm.contains("flushPendingClear()"))
        assertTrue(vm.contains("clearGate.request"))
    }

    @Test fun panelesConFundidoYEscalaMinimaYSinAnimar() {
        assertTrue(PanelFx.ENTER_SCALE in 0.95f..0.99f)
        assertTrue(PanelFx.EXIT_SCALE in 0.95f..1f)
        assertTrue(PanelFx.ENTER_MS in 150..250)
        assertEquals(0, PanelFx.enterMs(false))
        assertEquals(0, PanelFx.exitMs(false))
        val app = src("ui/TerminalApp.kt")
        assertTrue(app.contains("scaleIn") && app.contains("scaleOut"))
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
