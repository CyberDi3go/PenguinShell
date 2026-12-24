// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import static org.junit.Assert.*;

import org.junit.Test;

public class TouchLightTest {
    private static float brightest(TouchLight light) {
        float most = 0;
        for (int i = 0; i < TouchLight.CAP; i++) most = Math.max(most, light.level(i));
        return most;
    }

    @Test public void itHasNoVisibleBorder() {
        assertEquals(1, TouchLight.falloff(0), 0);
        assertEquals(0, TouchLight.falloff(1), 0);
        for (float r = .01f; r <= 1; r += .01f) {
            float step = TouchLight.falloff(r - .01f) - TouchLight.falloff(r);
            assertTrue("It only gets darker, and never at once", step >= 0 && step < .025f);
        }
        assertTrue(TouchLight.falloff(.9f) < .01f);
    }

    @Test public void itComesAndGoesLittleByLittle() {
        TouchLight light = new TouchLight(2);
        light.hold(100, 100);
        float before = 0;
        for (int i = 0; i < 60; i++) {
            light.advance(1 / 60f);
            float now = brightest(light);
            assertTrue(now >= before && now - before < .13f);
            before = now;
        }
        assertTrue(before > .98f);
        light.letGo();
        int frames = 0;
        while (light.isLit() && frames < 200) {
            light.advance(1 / 60f);
            assertTrue(before - brightest(light) < .07f);
            before = brightest(light);
            frames++;
        }
        assertTrue("Out in about a second and a half: " + frames, frames > 40 && frames < 110);
    }

    @Test public void itFollowsTheFinger() {
        TouchLight light = new TouchLight(2);
        light.hold(100, 100);
        light.follow(300, 100);
        light.advance(1 / 60f);
        assertTrue(light.x(0) > 100 && light.x(0) < 200);
        for (int i = 0; i < 40; i++) light.advance(1 / 60f);
        assertEquals(300, light.x(0), 1);
    }

    @Test public void manyTapsReuseTheSameLightsAndNeverStealTheHeldOne() {
        TouchLight light = new TouchLight(2);
        light.hold(50, 50);
        for (int i = 0; i < 30; i++) light.advance(1 / 60f);
        for (int i = 0; i < 20; i++) {
            light.tap(200, 200);
            light.advance(1 / 60f);
        }
        assertEquals(50, light.x(0), 0);
        assertTrue(light.level(0) > .9f);
        light.letGo();
        for (int i = 0; i < 120; i++) light.advance(1 / 60f);
        assertFalse(light.isLit());
        light.tap(10, 10);
        light.clear();
        assertFalse(light.isLit());
    }
}
