// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import org.junit.Test;
import static org.junit.Assert.*;
import static org.nivoshell.penguinshell.ui.mobile.CollisionFeedback.Pulse.*;

public final class CollisionFeedbackTest {
    @Test public void tinyOrNonphysicalContactsDoNotBuzz() {
        CollisionFeedback h = new CollisionFeedback();
        for (float v : new float[]{0, -70, 90, 104, Float.NaN, Float.POSITIVE_INFINITY})
            assertEquals(NONE, h.sample(v, 1200, false));
        assertEquals(SOFT, h.sample(180, 1200, false));
        assertEquals(NONE, h.sample(980, 1216, false));
        assertEquals(FIRM, h.sample(980, 1350, false));
        assertEquals(NONE, h.sample(1900, 1590, false));
        assertEquals(SOFT, h.sample(120, 2000, false));
        h.reset();
        assertEquals(FIRM, h.sample(900, 2010, false));
    }

    @Test public void aLongShakeIsBoundedEvenWhenEveryFrameHasAContact() {
        for (boolean saving : new boolean[]{true, false}) {
            CollisionFeedback h = new CollisionFeedback();
            int pulses = 0;
            for (int ms = 0; ms < 10_000; ms += 8) {
                CollisionFeedback.Pulse response = h.sample(1500, ms, saving);
                if (saving) assertNotEquals(FIRM, response);
                if (response != NONE) pulses++;
            }
            assertTrue(pulses >= 2 && pulses <= (saving ? 13 : 32));
        }
    }
}
