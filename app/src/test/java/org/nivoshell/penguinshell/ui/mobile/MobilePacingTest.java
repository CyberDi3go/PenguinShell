// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import org.junit.Test;
import static org.junit.Assert.*;

public final class MobilePacingTest {
    @Test public void alignToWholeDisplayPeriodsAndFallBackWithInvalidRates() {
        MobilePacing p = new MobilePacing();
        for (float hz : new float[]{60, 59.94f, 90, 120, 144, 165, 240}) {
            for (boolean saving : new boolean[]{true, false}) {
                p.configure(hz, saving);
                assertTrue(p.idleDelay > p.activeDelay);
                float rate = hz / (1 + (int)(p.activeDelay * hz / 1000));
                float idle = hz / (1 + (int)(p.idleDelay * hz / 1000));
                if (saving) {
                    assertTrue(rate <= 30.5 && idle <= 15.5);
                } else {
                    assertTrue(rate >= 29.5 && rate <= 60.5);
                    assertTrue(idle >= 29.5 && idle <= rate);
                }
                assertTrue(p.sensorMicros >= 20_000 && p.sensorMicros <= 33_333);
            }
        }
        for (float hz : new float[]{0, -20, Float.POSITIVE_INFINITY, Float.NaN, 900}) {
            p.configure(hz, false);
            assertEquals(0, p.activeDelay);
            assertEquals(25, p.idleDelay);
        }
    }

    @Test public void backgroundSwipesMustBeDeliberateAndRespectDisplayDensity() {
        for (float dp : new float[]{1, 1.5f, 2, 3.5f}) {
            assertFalse(MobilePacing.swipe(0, 55 * dp, dp, 100));
            assertFalse(MobilePacing.swipe(60 * dp, -70 * dp, dp, 300));
            assertFalse(MobilePacing.swipe(0, 90 * dp, dp, 800));
            assertFalse(MobilePacing.swipe(0, 90 * dp, dp, -1));
            assertTrue(MobilePacing.swipe(10 * dp, 65 * dp, dp, 200));
            assertTrue(MobilePacing.swipe(-10 * dp, -70 * dp, dp, 420));
        }
    }

    @Test public void pressureAnimationIsMonotonicAndClamped() {
        float before = 0;
        for (int i = -10; i <= 110; i++) {
            float value = MobilePacing.ease(i / 100f);
            assertTrue(value >= before && value <= 1);
            before = value;
        }
        assertEquals(1f, before, 0f);
    }
}
