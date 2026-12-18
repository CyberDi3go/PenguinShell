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

class VerticalHistorySwipeTest {

    @Test
    fun swipeUpPastThresholdTriggersHistoryPrevWhenListCannotScrollForward() {
        val d = VerticalHistorySwipeDetector(thresholdPx = 32f)
        assertEquals(HistorySwipeAction.NONE, d.onMove(0f, -20f, canScrollBackward = false, canScrollForward = false))
        assertEquals(HistorySwipeAction.HISTORY_PREV, d.onMove(2f, -15f, canScrollBackward = false, canScrollForward = false))
        assertTrue(d.isLockedVertical)
    }

    @Test
    fun swipeDownPastThresholdTriggersHistoryNextWhenListCannotScrollBackward() {
        val d = VerticalHistorySwipeDetector(thresholdPx = 32f)
        assertEquals(HistorySwipeAction.HISTORY_NEXT, d.onMove(-3f, 36f, canScrollBackward = false, canScrollForward = false))
        assertTrue(d.isLockedVertical)
    }

    @Test
    fun swipeUpYieldsToLazyColumnWhenListCanScrollForward() {
        val d = VerticalHistorySwipeDetector(thresholdPx = 32f)
        val res = d.onMove(0f, -40f, canScrollBackward = true, canScrollForward = true)
        assertEquals(HistorySwipeAction.IGNORE_OTHER_AXIS, res)
        assertTrue(d.isAborted)
        assertFalse(d.isLockedVertical)
    }

    @Test
    fun swipeDownYieldsToLazyColumnWhenListCanScrollBackward() {
        val d = VerticalHistorySwipeDetector(thresholdPx = 32f)
        val res = d.onMove(0f, 40f, canScrollBackward = true, canScrollForward = false)
        assertEquals(HistorySwipeAction.IGNORE_OTHER_AXIS, res)
        assertTrue(d.isAborted)
    }

    @Test
    fun swipeUpAtBottomOfLongOutputTriggersHistoryPrev() {
        // Mucha salida, pero el usuario ya está al final (`canScrollForward == false`).
        val d = VerticalHistorySwipeDetector(thresholdPx = 32f)
        val res = d.onMove(0f, -38f, canScrollBackward = true, canScrollForward = false)
        assertEquals(HistorySwipeAction.HISTORY_PREV, res)
        assertTrue(d.isLockedVertical)
    }

    @Test
    fun horizontalSwipeYieldsSoSwipeRightToAcceptStillWorks() {
        val d = VerticalHistorySwipeDetector(thresholdPx = 32f)
        val res = d.onMove(42f, -6f, canScrollBackward = false, canScrollForward = false)
        assertEquals(HistorySwipeAction.IGNORE_OTHER_AXIS, res)
        assertTrue(d.isAborted)
        // Incluso si luego el dedo baja, sigue ignorando este gesto.
        assertEquals(HistorySwipeAction.IGNORE_OTHER_AXIS, d.onMove(0f, -80f, false, false))
    }

    @Test
    fun continuousVerticalDragStepsThroughMultipleHistoryEntries() {
        val d = VerticalHistorySwipeDetector(thresholdPx = 32f)
        assertEquals(HistorySwipeAction.HISTORY_PREV, d.onMove(5f, -34f, false, false))
        assertEquals(HistorySwipeAction.NONE, d.onMove(10f, -18f, false, false))
        assertEquals(HistorySwipeAction.HISTORY_PREV, d.onMove(8f, -16f, false, false))
        assertEquals(HistorySwipeAction.HISTORY_NEXT, d.onMove(-4f, 35f, false, false))
    }

    @Test
    fun multiTouchAbortsImmediatelyForPinchAndPanic() {
        val d = VerticalHistorySwipeDetector(thresholdPx = 32f)
        d.onMove(0f, -16f, false, false)
        d.onMultiTouch()
        assertEquals(HistorySwipeAction.IGNORE_OTHER_AXIS, d.onMove(0f, -50f, false, false))
    }

    @Test
    fun startAreaExcludesSystemBackEdgesAndPanicCorner() {
        assertFalse(VerticalHistorySwipeDetector.isStartAllowed(x = 10f, y = 400f, width = 1080f, edgeLeft = 40f, edgeRight = 40f, panicCornerPx = 144f))
        assertFalse(VerticalHistorySwipeDetector.isStartAllowed(x = 1060f, y = 400f, width = 1080f, edgeLeft = 40f, edgeRight = 40f, panicCornerPx = 144f))
        assertFalse(VerticalHistorySwipeDetector.isStartAllowed(x = 980f, y = 50f, width = 1080f, edgeLeft = 40f, edgeRight = 40f, panicCornerPx = 144f))
        assertTrue(VerticalHistorySwipeDetector.isStartAllowed(x = 540f, y = 600f, width = 1080f, edgeLeft = 40f, edgeRight = 40f, panicCornerPx = 144f))
    }
}
