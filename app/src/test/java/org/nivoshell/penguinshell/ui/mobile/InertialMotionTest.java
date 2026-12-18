// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

/** Exercise the release sensor intervals and the same dp model used in previews. */
public final class InertialMotionTest {
    private static final long MS = 1_000_000L;
    private static final float G = 9.81f;

    private static Flow home(boolean gravity) {
        Flow world = new Flow();
        world.resize(390, 844);
        world.setSize(80);
        world.setGravity(gravity);
        world.sync(List.of("a", "b", "c", "d", "e", "f"));
        return world;
    }

    private static double speed(Flow.Item p) {
        return Math.hypot(p.velocityX(), p.velocityY());
    }

    @Test public void slowTurnsAndFlipsCannotLaunchFloatingIcons() {
        for (int rate : new int[]{15, 30, 45, 60, 120}) {
            Flow turning = home(false), steady = home(false);
            for (int i = 0; i < 10 * rate; i++) {
                float t = (float) i / rate;
                turning.step(1f / rate, t, (float) Math.sin(2*t), (float) Math.cos(2*t), false);
                steady.step(1f / rate, t, 0, 0, false);
                for (String id : List.of("a", "b", "c", "d", "e", "f")) {
                    Flow.Item p = turning.get(id);
                    assertEquals(steady.get(id).x, p.x, 0);
                    assertEquals(steady.get(id).y, p.y, 0);
                    assertTrue("Should remain easy to tap", speed(p) < 10);
                }
                assertFalse(turning.hasFastMotion());
                assertEquals(0, turning.consumeImpact(), 0);
            }
        }
    }

    @Test public void briefSideAndFaceKnocksNeedARealReturnToRest() {
        for (long dt : new long[]{20*MS, 33*MS}) {
            for (int sign : new int[]{-1, 1}) {
                TiltInput input = new TiltInput();
                input.sample(0, 0, 0, G, 0);
                input.sample(dt, 0, sign * 5.35f, G, 0);
                assertEquals(0, input.kickX, 0);
                input.setSensitivity(100); // Recomposition must not reset a pending knock.
                input.sample(dt * 2, 0, 0, G, 0);
                assertTrue(input.active);
                assertTrue(-sign * input.kickX > 200 && -sign * input.kickX < 400);
                assertEquals(0, input.kickY, 0);
                assertEquals(0, input.tx, 0);
                assertEquals(1, input.ty, 0);
                for (int i = 3; i <= 20; i++) {
                    input.sample(dt * i, 0, 0, G, 0);
                    assertEquals(0, input.kickX, 0);
                }
                input.sample(dt * 21, 0, 0, G, sign * 7.5f);
                input.sample(dt * 22, 0, 0, G, 0);
                assertTrue(input.kickNormal > 150 && input.kickNormal < 400);
                assertEquals(0, input.kickX, 0);
                assertEquals(0, input.kickY, 0);

                input.reset();
                input.sample(0, 0, 0, G, 0);
                for (int i = 1; i < 25; i++) {
                    input.sample(i * dt, 0, sign * 5.35f, G, 0);
                    assertEquals(0, input.kickX, 0);
                }
            }
        }
    }

    @Test public void shakeDirectionAndStrengthCarryThroughAtBothSensorRates() {
        for (int dt : new int[]{20, 33}) {
            float last = 0;
            for (float amplitude : new float[]{8, 10, 14, 18}) {
                TiltInput input = new TiltInput();
                float sum = 0;
                int count = 0;
                for (int ms = 0; ms < 4000; ms += dt) {
                    float x = amplitude * (float) Math.sin(2 * Math.PI * ms / 400);
                    input.sample(ms * MS, 0, x, G, 0);
                    if (input.kickX == 0) continue;
                    assertTrue(x * input.kickX < 0);
                    assertEquals(0, input.kickY, 0);
                    sum += Math.abs(input.kickX);
                    count++;
                }
                assertEquals("One impulse per half stroke", 20, count);
                assertTrue(sum > last);
                last = sum;
            }
        }
    }

    @Test public void flickCoastsThenReturnsToASelectableDrift() {
        for (int hz : new int[]{15, 30, 45, 60, 120}) {
            Flow world = home(false);
            world.resetMotion();
            world.grab("b");
            world.kick(830, 0);
            for (int i = 0; i < 4 * hz; i++) {
                world.step(1f/hz, i/(float)hz, 0, 0, false);
                assertEquals(0, speed(world.get("b")), 0);
                if (i == hz/5) assertTrue(world.hasFastMotion());
            }
            assertFalse(world.hasFastMotion());
            for (String id : List.of("a", "c", "d", "e", "f")) {
                assertTrue(speed(world.get(id)) < 12);
            }
        }
    }

    @Test public void reversingAShakeCancelsItsPlanarMomentum() {
        for (boolean gravity : new boolean[]{true, false}) {
            Flow world = home(gravity);
            world.resetMotion();
            world.kick(-670f, 275f);
            for (String id : List.of("a", "b", "c")) {
                Flow.Item p = world.get(id);
                assertTrue(p.velocityX() < -550 && p.velocityY() > 150);
            }
            world.kick(670f, -275f);
            for (String id : List.of("a", "b", "c")) {
                assertEquals(0, speed(world.get(id)), .01);
            }
        }
    }

    @Test public void previewResetDropsGrabsAndOldMomentumWithoutMovingIcons() {
        Flow world = home(true);
        assertTrue(Flow.pitch(80) >= 80 && Flow.pitch(80) <= 84);
        assertTrue(Flow.pitch(44) > 48);
        Flow.Item p = world.get("a");
        float x = p.x, y = p.y;
        world.grab("a");
        world.kick(700, -650);
        world.resetMotion();
        world.step(.04f, .04f, 0, 0, false);
        assertEquals(x, p.x, .01);
        assertEquals(y, p.y, .01);
        assertEquals(0, speed(world.get("b")), 0);
        world.kick(700, 0);
        assertTrue(p.velocityX() > 550);
    }

    @Test public void denseSlopedDrawerStopsRenderingAndWakesForAnImpulse() {
        for (int hz : new int[]{15, 30, 60}) {
            Flow world = new Flow();
            world.resize(720, 810);
            world.setSize(80);
            world.setGravity(true);
            List<String> ids = new ArrayList<>();
            for (int i = 0; i < 200; i++) ids.add(Integer.toString(i));
            world.sync(ids);
            for (int i = 0; i < hz * 12 && !world.isSleeping(); i++) {
                world.step(1f/hz, i/(float)hz, .3f, .95f, false);
            }
            assertTrue(world.isSleeping());
            world.kick(0, -670);
            assertFalse(world.isSleeping());
            assertTrue(world.get("1").velocityY() < -400);
        }
    }
}
