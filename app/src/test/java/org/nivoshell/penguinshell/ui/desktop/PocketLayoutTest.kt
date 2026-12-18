// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.*
import org.junit.Test

class PocketLayoutTest {
    @Test fun usesTouchpadUntilAnExplicitChoice() {
        assertTrue(PocketLayout.DEFAULT_TRACKPAD)
    }

    @Test fun waitsForKeyboardSpaceInsteadOfResizingTwice() {
        // Observed during first keyboard launch with three-button navigation.
        assertFalse(PocketLayout.docked(0, 0))
        assertFalse(PocketLayout.docked(68, 68))
        assertFalse(PocketLayout.docked(32, 68))
        assertTrue(PocketLayout.docked(402, 68))
        assertTrue(PocketLayout.docked(218, 0))
    }

    @Test fun heightOfGlassIsIndependentOfTheFullTouchTargets() {
        assertEquals(48, PocketLayout.HANDLE_DP)
        assertEquals(36, PocketLayout.BAR_HEIGHT_DP)
        assertEquals(PocketLayout.HANDLE_DP, 2 * PocketLayout.BAR_INSET_DP + PocketLayout.BAR_HEIGHT_DP)
        assertTrue(PocketLayout.TAB_HEIGHT_DP <= PocketLayout.BAR_HEIGHT_DP)
        assertTrue(PocketLayout.TAB_WIDTH_DP <= PocketLayout.HANDLE_DP / 2)
    }

    @Test fun landscapeReservesOneTouchColumnPlusTheOptionalKeyStrip() {
        assertEquals(48, PocketLayout.sideWidthDp(false))
        assertEquals(96, PocketLayout.sideWidthDp(true))
    }

    @Test fun tabAndBarRemainAtSamePhysicalCornerThroughCollapseAndRotation() {
        for (area in listOf(IntSize(360,780), IntSize(782,342), IntSize(208,540))) {
            for (size in listOf(IntSize(minOf(144,area.width),65), IntSize(48,65))) {
                for (direction in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
                    val bottom=area.height-size.height
                    assertEquals(IntOffset(0,bottom),PocketLayout.corner(true).align(size,area,direction))
                    assertEquals(IntOffset(area.width-size.width,bottom),
                        PocketLayout.corner(false).align(size,area,direction))
                }
            }
        }
    }

    @Test fun backSwipeRegionsOnlyInsetTheButtons() {
        val density = Density(2.75f)
        val bounds = PocketLayout.bounds(
            WindowInsets(0,0,0,0), WindowInsets(0,74,0,0),
            WindowInsets(28,0,30,68), WindowInsets(88,0,98,105)
        )
        for (dir in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
            assertEquals(0,bounds.frame.getLeft(density,dir))
            assertEquals(0,bounds.frame.getRight(density,dir))
            // A 48 dp button places its centre 66 px from its start at this density.
            assertEquals(28,bounds.touch.getLeft(density,dir))
            assertEquals(32,bounds.touch.getRight(density,dir))
        }
        assertEquals(74,bounds.frame.getTop(density))
        assertEquals(68,bounds.frame.getBottom(density))
    }

    @Test fun edgeTargetsStayOutsideTheMandatoryStripAndTheCentreClearsBackGestures() {
        for (scale in listOf(1f, 1.5f, 2.75f, 3f, 4f)) {
            val density = Density(scale)
            for (back in listOf(0, 40, 90, 120)) for (mandatory in listOf(0, 26, 42)) {
                val zero = WindowInsets(0,0,0,0)
                val result = PocketLayout.bounds(zero,zero,WindowInsets(mandatory,0,mandatory,0),
                    WindowInsets(back,0,back,0))
                val pad = result.touch.getLeft(density,LayoutDirection.Rtl)
                assertEquals(pad,result.touch.getRight(density,LayoutDirection.Ltr))
                assertEquals(maxOf(mandatory, back - (24 * scale).toInt()),pad)
                assertEquals(0,result.frame.getLeft(density,LayoutDirection.Ltr))
                assertEquals(0,result.frame.getRight(density,LayoutDirection.Rtl))
            }
        }
    }

    @Test fun physicalObstructionsAndNavigationBarsSurviveRotationWithoutDoublePadding() {
        val density = Density(3f)
        val dir = LayoutDirection.Ltr
        for (left in listOf(false,true)) {
            val bounds = PocketLayout.bounds(
                WindowInsets(if (left) 0 else 126,0,if (left) 126 else 0,42),
                WindowInsets(if (left) 84 else 0,0,if (left) 0 else 84,8),
                WindowInsets(0,0,0,24), WindowInsets(48,0,48,38)
            )
            assertEquals(if (left) 84 else 126,bounds.frame.getLeft(density,dir))
            assertEquals(if (left) 126 else 84,bounds.frame.getRight(density,dir))
            assertEquals(42,bounds.frame.getBottom(density))
        }
    }

    @Test fun onlyIgnoreKnownSideCamerasThatClearTheWholeTouchTarget() {
        val window = IntSize(2400,1080)
        val density = Density(3f)
        for (left in listOf(false,true)) {
            val x = if (left) 12 else 2328
            fun clear(rect: IntRect, viewport: IntSize = window) =
                PocketLayout.cameraAboveHandle(left,viewport,rect,84,72,201)
            assertTrue(clear(IntRect(x,500,x+60,580)))
            assertFalse(clear(IntRect(x,750,x+60,807)))
            assertFalse(clear(IntRect(x,810,x+60,890)))
            assertFalse(clear(IntRect(x,500,x+60,580),IntSize(2400,640)))
            assertFalse(clear(IntRect(0,0,0,0)))
            assertFalse(clear(IntRect(x,-1,x+60,60)))
            assertFalse(clear(IntRect(1200,500,1300,580)))
            assertFalse(clear(IntRect(x,500,x+60,580),IntSize(1080,480)))
        }
        val bounds = PocketLayout.bounds(WindowInsets(8,0,9,24),WindowInsets(84,0,0,0),
            WindowInsets(0,0,0,72),WindowInsets(40,0,40,72),cameraAbove = true)
        assertEquals(8,bounds.frame.getLeft(density,LayoutDirection.Ltr))
        assertEquals(8,bounds.frame.getLeft(density,LayoutDirection.Rtl))
        assertEquals(72,bounds.frame.getBottom(density))
    }

    @Test fun evenTheTransparentPartOfTheTargetMustClearTheCamera() {
        val window = IntSize(2400,1080)
        val camera = IntRect(12,750,72,816)
        val target = PocketLayout.HANDLE_BOTTOM_DP + PocketLayout.HANDLE_DP
        val glass = target - PocketLayout.BAR_INSET_DP
        fun clears(height: Int) = PocketLayout.cameraAboveHandle(
            true,window,camera,84,72,3*(height + 2))
        assertTrue(clears(glass))
        assertFalse(clears(target))
    }
}
