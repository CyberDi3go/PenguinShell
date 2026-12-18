/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** mitad derecha = 50 % del ancho visible; un drag a la derecha nunca hace scroll. */
class R21HistoryZoneTest {

    @Test fun midpointIsHalfOfVisibleWidth() {
 // 1080 de pantalla visible: 539 izquierda, 540 derecha.
        assertFalse(HistorySwipeZone.isHistoryHalf(539f, 1080f, true))
        assertTrue(HistorySwipeZone.isHistoryHalf(540f, 1080f, true))
        assertTrue(HistorySwipeZone.isHistoryHalf(540f, 1080f, true))
        assertFalse(HistorySwipeZone.isHistoryHalf(540f, 1080f, false))
    }

    @Test fun midpointIgnoresAsymmetricChildInsets() {
 // Recorte o barra de 80 px a la izquierda, 0 a la derecha: el contenido mide 1000.
 // El centro visual de la terminal (1080/2 = 540) cae en local x = 460, no en 500.
        val left = 80f
        val visible = 1080f
        assertEquals(540f, HistorySwipeZone.toVisibleX(460f, left))
        assertFalse(HistorySwipeZone.isHistoryHalf(HistorySwipeZone.toVisibleX(459f, left), visible, true))
        assertTrue(HistorySwipeZone.isHistoryHalf(HistorySwipeZone.toVisibleX(460f, left), visible, true))
 // Si se usara el ancho del hijo (1000), 460 sería izquierda: la división se vería desplazada.
        assertFalse(HistorySwipeZone.isHistoryHalf(460f, 1000f, true))
    }

    @Test fun rightHalfPaddingDoesNotShiftBoundary() {
 // Padding simétrico 12+12 sobre 1080: el 50 % visible sigue siendo 540.
        val pad = 12f
        val visible = 1080f
        assertFalse(HistorySwipeZone.isHistoryHalf(HistorySwipeZone.toVisibleX(527f, pad), visible, true))
        assertTrue(HistorySwipeZone.isHistoryHalf(HistorySwipeZone.toVisibleX(528f, pad), visible, true))
    }

    @Test fun dragOnRightNeverScrollsEvenDuringFling() {
        assertTrue(HistorySwipeZone.blockListScroll(true))
        assertFalse(HistorySwipeZone.blockListScroll(false))
        assertFalse(HistorySwipeZone.listScrollEnabled(true))
        assertTrue(HistorySwipeZone.shouldCancelFling(historyFingerDown = true, scrollInProgress = true))
        assertFalse(HistorySwipeZone.shouldCancelFling(historyFingerDown = true, scrollInProgress = false))
        assertFalse(HistorySwipeZone.shouldCancelFling(historyFingerDown = false, scrollInProgress = true))
    }

    @Test fun lockIsImmediateWithoutRecomposition() {
        val lock = HistoryScrollLock()
        assertFalse(lock.locked)
        lock.set(true)
        assertTrue(lock.locked)
        lock.set(false)
        assertFalse(lock.locked)
    }
}
