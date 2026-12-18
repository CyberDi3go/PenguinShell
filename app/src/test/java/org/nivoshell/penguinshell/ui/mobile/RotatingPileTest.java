// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public final class RotatingPileTest {
    @Test public void angleSurvivesSleepGrabAndResize() {
        Flow f = new Flow();
        f.resize(400, 800);
        f.setGravity(true);
        f.sync(Collections.singletonList("a"));
        f.grab("a");
        f.drag(200, 400);
        f.release(680, 0, 0, -12);
        for (int i = 0; i < 600; i++) f.step(1f/60, i/60f, 0, 0, false);
        assertTrue(f.isSleeping());
        float angle = f.get("a").a;
        assertTrue(Math.abs(angle) > .1f);
        f.grab("a");
        assertEquals(angle, f.get("a").a, 0);
        f.release(0, 0, 0, 0);
        f.resize(440, 780);
        assertEquals(angle, f.get("a").a, 0);
    }

    @Test public void crowdedDrawerRejectsNoiseButWakesOnCumulativeTilt() {
        for (int count : new int[]{140, 225, 320}) {
            Flow f = new Flow();
            f.resize(384, 743);
            f.setSize(80);
            f.setGravity(true);
            ArrayList<String> ids = new ArrayList<>();
            for (int i = 0; i < count; i++) ids.add("pkg." + i);
            f.sync(ids);
            Random rng = new Random(122);
            float t = 0;
            while (t < 7) {
                float dt = rng.nextInt(7) == 1 ? .050f : .033f;
                t += dt;
                float noise = (float)(.003*rng.nextGaussian() + .003*Math.sin(10*t));
                f.step(dt, t, noise, 1 + .4f*noise, false);
            }
            assertTrue(f.isSleeping());
            float[][] rest = new float[count][];
            for (int i = 0; i < count; i++) {
                Flow.Item p = f.get(ids.get(i));
                rest[i] = new float[]{p.x, p.y, p.a};
            }
            for (int i = 0; i < 180; i++) {
                f.step(1f/60, t += 1f/60, (i%2 == 0 ? .015f : -.015f), 1, false);
                assertTrue(f.isSleeping());
            }
            for (int i = 0; i < count; i++) {
                Flow.Item p = f.get(ids.get(i));
                assertArrayEquals(rest[i], new float[]{p.x, p.y, p.a}, 0);
            }
            for (int i = 1; i <= 8; i++) f.step(1f/60, t += 1f/60, i*.005f, 1, false);
            assertFalse(f.isSleeping());
        }
    }
}
