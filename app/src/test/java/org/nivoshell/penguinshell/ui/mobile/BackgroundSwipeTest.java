// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import org.junit.Test;
import static org.junit.Assert.*;
import static org.nivoshell.penguinshell.ui.mobile.BackgroundSwipe.*;

public final class BackgroundSwipeTest {
    @Test public void homeReportsEachDirectionSeparately() {
        for (float dp : new float[]{1, 1.5f, 2, 3.5f}) {
            assertEquals(UP, resolve(-10 * dp, -70 * dp, dp, 420, false));
            assertEquals(DOWN, resolve(10 * dp, 65 * dp, dp, 200, false));
            assertEquals(RIGHT, resolve(56 * dp, -8 * dp, dp, 650, false));
            assertEquals(LEFT, resolve(-90 * dp, 14 * dp, dp, 140, false));
        }
    }

    @Test public void rejectShortSlowOrAmbiguousSwipesOnEitherAxis() {
        for (float dp : new float[]{1, 1.5f, 2, 3.5f}) {
            assertNull(resolve(0, 55 * dp, dp, 100, false));
            assertNull(resolve(-55 * dp, 0, dp, 100, false));
            assertNull(resolve(60 * dp, -70 * dp, dp, 300, false));
            assertNull(resolve(-70 * dp, 60 * dp, dp, 300, false));
            assertNull(resolve(0, 90 * dp, dp, 800, false));
            assertNull(resolve(90 * dp, 0, dp, 651, false));
            assertNull(resolve(0, 90 * dp, dp, -1, false));
        }
    }

    @Test public void drawerSearchesOrGoesBack() {
        assertEquals(FILTER_DRAWER, resolve(2, -60, 1, 200, true));
        assertEquals(BACK, resolve(-12, 72, 1, 200, true));
        assertEquals(FILTER_DRAWER, resolve(-110, 0, 1, 200, true));
        assertEquals(FILTER_DRAWER, resolve(110, 5, 1, 200, true));
    }

    @Test public void aDoubleTapNeedsTwoCloseAndSeparateTouches() {
        for (float dp : new float[]{1, 2, 3.5f}) {
            assertTrue(pairs(180, 10 * dp, -12 * dp, dp));
            assertTrue(pairs(340, 0, 48 * dp, dp));
            assertFalse(pairs(341, 0, 0, dp));
            assertFalse(pairs(180, 40 * dp, 40 * dp, dp));
            // A bounce of the same contact and an unset previous tap are not a pair.
            assertFalse(pairs(12, 0, 0, dp));
            assertFalse(pairs(Long.MAX_VALUE / 2, 0, 0, dp));
        }
    }
}
