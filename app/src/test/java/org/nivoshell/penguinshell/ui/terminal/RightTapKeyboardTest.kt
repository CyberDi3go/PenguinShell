// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.terminal

import android.content.res.Configuration
import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.ui.components.HistorySwipeZone

class RightTapKeyboardTest {
    @Test fun portraitKeepsEnterAcrossKeyboardAndAutoFollow() {
        for (width in listOf(360, 720, 1080, 1440)) {
            for (height in listOf(width * 2, width + 1, width, width - 1, width / 2)) {
                val split = HistorySwipeZone.splitFor(width, height, Configuration.ORIENTATION_PORTRAIT)
                for (ime in listOf(true, false)) for (scrolling in listOf(true, false)) {
                    for (x in listOf(width / 2f, width * .75f, width - 3f)) {
                        assertTrue(RightTapEnter.dispatchTap(split, x, width.toFloat(), true, scrolling, false))
                        assertTrue(RightTapEnter.shouldExecute(split, x, width.toFloat(), false, true))
                        assertEquals(SoftKeyboardPolicy.TapAction.Nothing,
                            SoftKeyboardPolicy.tapAction(split, x, width.toFloat(), ime))
                    }
                }
            }
        }
    }

    @Test fun leftAndLandscapeKeepKeyboardControls() {
        assertTrue(HistorySwipeZone.splitFor(360, 640))
        assertFalse(HistorySwipeZone.splitFor(640, 360))
        assertFalse(HistorySwipeZone.splitFor(0, 640))
        assertFalse(HistorySwipeZone.splitFor(360, 640, Configuration.ORIENTATION_LANDSCAPE))
        assertFalse(RightTapEnter.dispatchTap(true, 100f, 360f, true, true, false))
        assertFalse(RightTapEnter.dispatchTap(false, 300f, 360f, true, true, false))
        assertFalse(RightTapEnter.dispatchTap(true, 300f, 360f, true, true, true))
        assertTrue(RightTapEnter.dispatchTap(true, 100f, 360f, true, false, false))
    }

    @Test fun edgesOnlyConsumeMovementAfterDragOrSecondPointer() {
        for (distance in listOf(0f, 1f, 7.99f, 8f)) {
            assertFalse(HistorySwipeZone.blockEdgeMotion(false, 1, distance, 8f))
        }
        assertTrue(HistorySwipeZone.blockEdgeMotion(false, 1, 8.01f, 8f))
        assertTrue(HistorySwipeZone.blockEdgeMotion(false, 2, 0f, 8f))
        assertTrue(HistorySwipeZone.blockEdgeMotion(true, 1, 0f, 8f))
        assertTrue(HistorySwipeZone.blockEdgeMotion(false, 1, Float.NaN, 8f))
    }

    @Test fun onScreenKeyboardDoesNotBypassCommandGuards() {
        for (height in listOf(640, 290)) {
            val split = HistorySwipeZone.splitFor(360, height, Configuration.ORIENTATION_PORTRAIT)
            assertFalse(RightTapEnter.shouldExecute(split, 280f, 360f, false, false))
            assertFalse(RightTapEnter.shouldExecute(split, 280f, 360f, true, true))
            assertFalse(RightTapEnter.shouldExecute(split, 179f, 360f, false, true))
            assertFalse(RightTapEnter.shouldExecute(split, 280f, 360f, false, true, 9f, 8f))
            assertFalse(RightTapEnter.shouldExecute(split, 280f, 360f, false, true, multiTouch = true))
            assertFalse(RightTapEnter.outsideEditor(200f, androidx.compose.ui.geometry.Rect(0f, 180f, 360f, 232f)))
        }
    }
}
