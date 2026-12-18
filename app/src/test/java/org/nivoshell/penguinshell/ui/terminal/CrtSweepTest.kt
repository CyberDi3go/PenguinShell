// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.terminal

import org.junit.Assert.*
import org.junit.Test

class CrtSweepTest {
    @Test fun onlyVisibleActiveSurfacesAnimate() {
        for (i in 0..15) {
            assertEquals(i == 7, CrtSweep.canMove(i and 1 != 0, i and 2 != 0, i and 4 != 0, i and 8 != 0))
        }
        assertTrue(CrtSweep.FRAME_MS >= 67L)
    }

    @Test fun linesMoveAtAllSpeedsAndReturnToPhaseZero() {
        for (speed in 1..3) {
            val sweep = CrtSweep(2, speed)
            assertEquals(0f, sweep.phase(sweep.period), 0f)
            assertEquals(0f, sweep.phase(-1), 0f)
            assertTrue(sweep.lineOffset(sweep.phase(201), 7f) > -7f)
            assertEquals(sweep.lineOffset(sweep.phase(201),7f),
                sweep.lineOffset(sweep.phase(201 + sweep.period * 1_000_000L),7f), .001f)
        }
    }

    @Test fun theRepeatedPatternCoversBothEdgesOfTheViewport() {
        val sweep = CrtSweep(3, 3)
        for (pitch in 4..15) for (t in 0L..sweep.period step 17L) {
            val top = sweep.lineOffset(sweep.phase(t), pitch.toFloat())
            assertTrue(top <= 0f)
            assertTrue(top + pitch >= 0f)
        }
    }

    @Test fun sweepEntersAndLeavesWithoutWrappingThroughTheMiddle() {
        val sweep = CrtSweep(2, 2)
        assertEquals(-100f, sweep.beamOffset(0f, 900f, 100f), 0f)
        assertEquals(400f, sweep.beamOffset(.5f, 900f, 100f), 0f)
        assertEquals(900f, sweep.beamOffset(1f, 900f, 100f), 0f)
    }

    @Test fun intensityIsBoundedAndIndependentOfSpeed() {
        val low = CrtSweep(-1, -8)
        val medium = CrtSweep(2, 2)
        val high = CrtSweep(12, 4)
        assertTrue(low.lineAlpha > 0 && low.lineAlpha < medium.lineAlpha)
        assertTrue(high.lineAlpha > medium.lineAlpha && high.lineAlpha < .12f)
        assertTrue(high.shadowAlpha < .15f && high.glowAlpha < .1f)
        assertTrue(low.period > medium.period && medium.period > high.period)
        assertEquals(high.period, CrtSweep(1, 3).period)
    }
}
