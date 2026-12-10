/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** curva de los gestos arriba/abajo. */
class SwipeCurveTest {

    @Test fun defaultIsNormalAndSlowerThanBefore() {
        assertEquals(SwipeSpeed.NORMAL, SwipeSpeed.DEFAULT)
        assertEquals(SwipeSpeed.NORMAL, SwipeSpeed.fromId(null))
        assertEquals(SwipeSpeed.SLOW, SwipeSpeed.fromId("slow"))
        assertEquals(SwipeSpeed.NORMAL, SwipeSpeed.fromId("bogus"))
 // FAST = comportamiento anterior (32 dp por paso, sin espera).
        assertTrue(SwipeSpeed.NORMAL.firstDp > SwipeSpeed.FAST.firstDp)
        assertTrue(SwipeSpeed.SLOW.repeatDp > SwipeSpeed.NORMAL.repeatDp)
        assertEquals(SwipeSpeed.NORMAL, SwipeSpeed.SLOW.next())
        assertEquals(SwipeSpeed.SLOW, SwipeSpeed.FAST.next())
    }

    @Test fun firstStepNeedsThreshold() {
        val c = VerticalStepCurve(firstPx = 40f, repeatPx = 60f, minIntervalMs = 150, damping = 0.5f)
        assertEquals(0, c.onMove(-20f, 0))
        assertEquals(0, c.onMove(-19f, 10))
        assertEquals(-1, c.onMove(-2f, 20))
        assertEquals(1, c.stepCount)
    }

    @Test fun repeatsAreDampedAndRateLimited() {
        val c = VerticalStepCurve(firstPx = 40f, repeatPx = 60f, minIntervalMs = 150, damping = 0.5f)
        assertEquals(1, c.onMove(40f, 0))
 // 100 px reales * 0.5 = 50 < 60: aún no.
        assertEquals(0, c.onMove(100f, 200))
        assertEquals(1, c.onMove(20f, 210))
 // Recorrido suficiente pero demasiado pronto: espera.
        assertEquals(0, c.onMove(200f, 260))
        assertEquals(1, c.onMove(1f, 400))
        assertEquals(3, c.stepCount)
    }

    @Test fun directionChangeStartsFresh() {
        val c = VerticalStepCurve(firstPx = 40f, repeatPx = 60f, minIntervalMs = 150, damping = 1f)
        assertEquals(-1, c.onMove(-40f, 0))
        assertEquals(0, c.onMove(-30f, 10))
        assertEquals(0, c.onMove(50f, 20)) // cambio de sentido: lo acumulado arriba se pierde
        assertEquals(1, c.onMove(10f, 30)) // otro sentido no espera el intervalo
    }

    @Test fun fastBehavesLikeBefore() {
        val c = VerticalStepCurve.of(SwipeSpeed.FAST, density = 1f)
        assertEquals(-1, c.onMove(-32f, 0))
        assertEquals(-1, c.onMove(-32f, 1))
        assertEquals(-1, c.onMove(-32f, 2))
    }

    @Test fun detectorUsesCurveAfterLock() {
        val curve = VerticalStepCurve(firstPx = 40f, repeatPx = 60f, minIntervalMs = 150, damping = 1f)
        val d = VerticalHistorySwipeDetector(thresholdPx = 40f, curve = curve)
        assertEquals(HistorySwipeAction.HISTORY_PREV, d.onMove(0f, -40f, false, false, 0))
        assertEquals(HistorySwipeAction.NONE, d.onMove(0f, -60f, false, false, 50)) // muy pronto
        assertEquals(HistorySwipeAction.HISTORY_PREV, d.onMove(0f, -1f, false, false, 200))
    }

    @Test fun lineTrackerUsesCurve() {
        val curve = VerticalStepCurve(firstPx = 40f, repeatPx = 60f, minIntervalMs = 150, damping = 1f)
        val t = io.github.cyberdi3go.penguinshell.ui.terminal.LineGestureTracker(
            thresholdPx = 32f, charWidthPx = 10f, startsOnText = false, curve = curve,
        )
        assertTrue(t.onMove(0f, -35f, 0).isEmpty()) // 35 < 40 (antes bastaban 32)
        assertEquals(listOf(io.github.cyberdi3go.penguinshell.ui.terminal.LineStep.HistoryPrev), t.onMove(0f, -6f, 10))
        assertTrue(t.onMove(0f, -60f, 50).isEmpty())
        assertEquals(listOf(io.github.cyberdi3go.penguinshell.ui.terminal.LineStep.HistoryPrev), t.onMove(0f, -1f, 200))
    }
}
