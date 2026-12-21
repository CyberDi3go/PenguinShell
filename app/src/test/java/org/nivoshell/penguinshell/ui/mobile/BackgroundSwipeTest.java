// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import org.junit.Test;
import static org.junit.Assert.*;
import static org.nivoshell.penguinshell.ui.mobile.BackgroundSwipe.*;

public final class BackgroundSwipeTest {
    @Test public void homeMapsBothHorizontalDirectionsAndKeepsVerticalActionsDistinct() {
        for (float dp : new float[]{1, 1.5f, 2, 3.5f}) {
            assertEquals(OPEN_DRAWER, resolve(-10 * dp, -70 * dp, dp, 420, false));
            assertEquals(NOTIFICATIONS, resolve(10 * dp, 65 * dp, dp, 200, false));
            assertEquals(QUICK_SEARCH, resolve(56 * dp, -8 * dp, dp, 650, false));
            assertEquals(QUICK_SEARCH, resolve(-90 * dp, 14 * dp, dp, 140, false));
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

    @Test public void drawerOnlyFiltersOrNavigatesBack() {
        assertEquals(FILTER_DRAWER, resolve(2, -60, 1, 200, true));
        assertEquals(BACK, resolve(-12, 72, 1, 200, true));
        assertNull(resolve(-110, 0, 1, 200, true));
        assertNull(resolve(110, 5, 1, 200, true));
    }
}
