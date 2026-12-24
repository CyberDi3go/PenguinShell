// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import org.junit.Test;
import static org.junit.Assert.*;

public final class MobilePacingTest {
    @Test public void alignToWholeDisplayPeriodsAndFallBackWithInvalidRates() {
        MobilePacing p = new MobilePacing();
        for (float hz : new float[]{60, 59.94f, 90, 120, 144, 165, 240}) {
            for (boolean saving : new boolean[]{true, false}) {
                p.configure(hz, saving, false, 0);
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
            p.configure(hz, false, true, 0);
            assertEquals(0, p.activeDelay);
            assertEquals(25, p.idleDelay);
        }
    }

    @Test public void smoothGesturesUseFastScreensUntilThePhoneStruggles() {
        MobilePacing p = new MobilePacing();
        for (float hz : new float[]{90, 120}) {
            p.configure(hz, false, true, 0);
            assertEquals(0, p.activeDelay);
            assertTrue(p.idleDelay > 0);
        }
        // A single long frame is no reason to slow down.
        for (int i = 0; i < 300; i++) assertFalse(p.strained(i % 40 == 0 ? 30 : 8.33f, 0));
        boolean slow = false;
        for (int i = 0; i < 180; i++) slow |= p.strained(i % 2 == 0 ? 17 : 8.33f, 1000);
        assertTrue(slow);
        p.configure(120, false, true, 2000);
        assertTrue(p.activeDelay > 0);
        p.configure(120, false, true, 30_000);
        assertEquals(0, p.activeDelay);
        // Battery saver always wins.
        p.configure(120, true, true, 30_000);
        assertTrue(p.activeDelay > 20);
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
