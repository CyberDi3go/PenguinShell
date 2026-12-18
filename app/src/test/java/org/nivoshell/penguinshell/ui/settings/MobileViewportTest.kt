// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.*
import org.junit.Assert.*
import org.junit.Test

class MobileViewportTest {
    private val dp = Density(2.625f)
    @Test fun hiddenStatusIgnoresTransientInsetsButRetainsNavigationAndKeyboard() {
        val standard = WindowInsets(36, 103, 55, 815)
        val none = WindowInsets(0, 0, 0, 0)
        val shown = MobileViewport.padding(standard, none, MobileViewport.reachesTop(true, false))
        val full = MobileViewport.padding(standard, none, MobileViewport.reachesTop(false, false))
        assertEquals(103, shown.getTop(dp))
        assertEquals(0, full.getTop(dp))
        assertEquals(36, full.getLeft(dp, LayoutDirection.Rtl))
        assertEquals(55, full.getRight(dp, LayoutDirection.Ltr))
        assertEquals(815, full.getBottom(dp))
        assertEquals(42, MobileViewport.padding(standard, WindowInsets(top = 42), true).getTop(dp))
        assertFalse(MobileViewport.reachesTop(false, true))
    }

    @Test fun transientBarsDoNotMoveTheFloorOrTheCamera() {
        val cutout = WindowInsets(5, 70, 0, 3)
        val status = WindowInsets(top = 87)
        val nav = WindowInsets(right = 44, bottom = 65)
        fun insets(show: Boolean, hide: Boolean, drawer: Boolean = false) =
            MobileViewport.layout(if (drawer) WindowInsets(5, 70, 0, 470) else cutout,
                WindowInsets(top = 10), status, nav, show, hide, MobileViewport.reachesTop(show, drawer))
        for (show in listOf(false, true)) for (hide in listOf(false, true)) {
            val home = insets(show, hide)
            assertEquals(if (show) 87 else 10, home.getTop(dp))
            assertEquals(if (hide) 3 else 65, home.getBottom(dp))
            assertEquals(if (hide) 0 else 44, home.getRight(dp, LayoutDirection.Ltr))
            assertEquals(5, home.getLeft(dp, LayoutDirection.Ltr))
            val drawer = insets(show, hide, true)
            assertEquals(if (show) 87 else 70, drawer.getTop(dp))
            assertEquals(470, drawer.getBottom(dp))
        }
    }

    @Test fun onlyLocalCameraPixelsAreObstacles() {
        val cuts = listOf(IntRect(0,0,45,38), IntRect(469,11,569,86), IntRect(970,371,1080,490))
        val field = IntSize(900, 2000)
        val pos = IntOffset(36, 12)
        val local = MobileViewport.cameras(cuts, 86, pos, field)
        assertArrayEquals(floatArrayOf(0f,0f,9f,26f,433f,0f,533f,74f), local, .001f)
        assertNull(MobileViewport.cameras(cuts, 86, IntOffset(0, 86), field))
        assertNull(MobileViewport.cameras(cuts, 0, IntOffset.Zero, field))
        assertNull(MobileViewport.cameras(emptyList(), 86, pos, field))
        assertNull(MobileViewport.cameras(cuts, 86, pos, IntSize.Zero))
    }
}
