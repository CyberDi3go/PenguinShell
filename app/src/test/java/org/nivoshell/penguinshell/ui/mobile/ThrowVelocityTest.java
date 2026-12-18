// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import org.junit.Test;
import static org.junit.Assert.*;

public final class ThrowVelocityTest {
    private final ThrowVelocity v = new ThrowVelocity();

    @Test public void delayedBatchesAndMissingPlatformVelocityKeepActualTrajectory() {
        for (int hz : new int[]{30,60,90,120,165,240}) {
            v.start(0,0,0);
            for (int i=1; i<=hz; i++) {
                long t = Math.round(i*1000d/hz);
                v.add(t, .7f*t, -.43f*t);
            }
            v.finish(0,0);
            assertEquals(700,v.vx,.03);
            assertEquals(-430,v.vy,.03);
        }
        v.start(200,20,20);
        v.add(240,60,20);
        v.finish(0,0);
        assertEquals(1000,v.vx,.01);
    }

    @Test public void releaseFollowsLastTurnAndRejectsAnOldPlatformVector() {
        v.start(0,0,100);
        for (int i=1; i<=8; i++) v.add(i*10, 10*i,100);
        v.add(90,64,100);
        v.add(100,48,100);
        v.finish(1400,0);
        assertEquals(-1600,v.vx,.05);
        assertEquals(0,v.vy,.001);
    }

    @Test public void stopBeforeLiftBrakesAndJitterDoesNotLaunch() {
        float last = Float.MAX_VALUE;
        for (int pause : new int[]{0,15,28,40,52,60,110,400}) {
            v.start(0,0,0);
            v.add(20,18,0);
            v.add(40,36,0);
            v.add(40+pause,36,0);
            v.finish(900,0);
            assertTrue(v.vx >= 0 && v.vx <= last);
            if (pause >= 56) assertEquals(0,v.vx,0);
            last = v.vx;
        }
        v.start(20,106,100);
        v.add(30,106.9f,100);
        v.finish(400,0);
        assertEquals(0,v.vx,0);
    }

    @Test public void duplicateEventsAndExtremeInputsStayFinite() {
        v.start(20,0,0);
        v.add(20,4,0);
        v.add(18,-7,0);
        v.add(21,Float.NaN,3);
        v.finish(2600,2600);
        assertEquals(0,v.vx,0);
        v.add(26,604,600);
        v.finish(Float.POSITIVE_INFINITY,Float.NaN);
        assertEquals(2600,Math.hypot(v.vx,v.vy),.05);
        assertEquals(v.vx,v.vy,.01);
    }
}
