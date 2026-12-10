/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryZoneR11Test {
    @Test fun zonaConElAnchoActual() {
        // Teclado abierto: misma anchura, otra altura; la mitad depende solo del ancho al bajar el dedo.
        assertTrue(HistorySwipeZone.isHistoryHalf(600f, 1080f, true))
        assertFalse(HistorySwipeZone.isHistoryHalf(530f, 1080f, true))
        assertTrue(HistorySwipeZone.isHistoryHalf(540f, 1080f, true))
    }

    @Test fun primerMovimientoEnDiagonalYaSeReclama() {
        val px = 5f
        assertTrue(HistorySwipeZone.claimsVertical(6f, 6f, px))
        assertTrue(HistorySwipeZone.claimsVertical(-3f, -9f, px))
        assertFalse(HistorySwipeZone.claimsVertical(9f, 6f, px))
        // Temblor mínimo: no se reclama (deslizar a la derecha sigue llegando al gesto de aceptar).
        assertFalse(HistorySwipeZone.claimsVertical(0f, 4f, px))
    }

    @Test fun listaQuietaConElDedoEnLaMitadDeHistorial() {
        assertFalse(HistorySwipeZone.listScrollEnabled(true))
        assertTrue(HistorySwipeZone.listScrollEnabled(false))
    }

    @Test fun detectorBloqueadoConLaListaQueSiPodriaDesplazarse() {
        // En la mitad de historial se pasa canScroll = false: siempre historial, nunca cede a la lista.
        val d = VerticalHistorySwipeDetector(thresholdPx = 10f)
        assertTrue(d.onMove(0f, -12f, false, false) == HistorySwipeAction.HISTORY_PREV)
        val e = VerticalHistorySwipeDetector(thresholdPx = 10f)
        assertTrue(e.onMove(0f, -12f, true, true) == HistorySwipeAction.IGNORE_OTHER_AXIS)
    }
}
