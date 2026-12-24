// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** Home and the drawer without physics, and the keyboard under the drawer. */
public final class StillFlowTest {
    private float clock;

    private static List<String> ids(int n) {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < n; i++) ids.add("app-" + i);
        return ids;
    }

    private static Flow scene(int n, boolean river) {
        Flow flow = new Flow();
        flow.resize(384, 780);
        flow.setCalm(true);
        flow.setSoftness(.5f);
        flow.setSize(river ? 60 : 72);
        flow.setRiver(river);
        flow.sync(ids(n));
        return flow;
    }

    private void run(Flow flow, float seconds) {
        for (int i = 0; i < seconds * 60; i++) {
            flow.advanceStream(1 / 60f, false);
            flow.step(1 / 60f, clock += 1 / 60f, .4f, .6f, false);
        }
    }

    private static float[] places(Flow flow, int n) {
        float[] at = new float[2 * n];
        for (int i = 0; i < n; i++) {
            at[2 * i] = flow.get("app-" + i).x;
            at[2 * i + 1] = flow.get("app-" + i).y;
        }
        return at;
    }

    private static void apart(Flow flow, int n) {
        for (int i = 0; i < n; i++) for (int j = 0; j < i; j++) {
            Flow.Item a = flow.get("app-" + i), b = flow.get("app-" + j);
            assertTrue(i + "/" + j, Math.hypot(a.x - b.x, a.y - b.y) > a.size);
        }
    }

    @Test public void withoutPhysicsNothingMovesUnlessAFingerDoesIt() {
        for (boolean river : new boolean[]{false, true}) for (boolean gravity : new boolean[]{false, true}) {
            Flow flow = scene(river ? 80 : 14, river);
            if (!river) flow.setGravity(gravity);
            run(flow, 1);
            flow.setPhysics(false);
            run(flow, 1.5f);
            assertTrue("asleep", flow.isSleeping());
            apart(flow, river ? 28 : 14);
            float[] before = places(flow, 14);
            for (int i = 0; i < 40; i++) {
                flow.kick(i % 2 == 0 ? 1800 : -1800, 900);
                flow.kickNormal(900);
                flow.push(40, -40);
                flow.wave(200, 300, 900);
                flow.shove(300, 300);
                flow.attract(200, 300);
                run(flow, .05f);
                assertEquals(0, flow.consumeImpact(), 0);
            }
            assertArrayEquals(before, places(flow, 14), 0);
            assertTrue(flow.isSleeping() && flow.waveCount() == 0);
        }
    }

    @Test public void turningThemOnAgainBringsEveryIconBack() {
        Flow flow = scene(14, false);
        run(flow, 6);
        float[] before = places(flow, 14);
        flow.setPhysics(false);
        run(flow, 3);
        flow.setPhysics(true);
        run(flow, 2);
        float[] after = places(flow, 14);
        for (int i = 0; i < before.length; i++) assertEquals("place " + i / 2, before[i], after[i], 26);
        // The arrangement chosen before is still there too.
        Flow orbit = scene(14, false);
        orbit.setFormation(Flow.ORBIT);
        run(orbit, 1);
        orbit.setPhysics(false);
        assertFalse(orbit.isOrbiting());
        run(orbit, 1);
        orbit.setPhysics(true);
        assertTrue(orbit.isOrbiting());
    }

    @Test public void anIconTakesTheSeatWhereItIsPutDown() {
        for (boolean physics : new boolean[]{false, true}) {
            Flow flow = scene(12, false);
            flow.setFormation(Flow.ORDER);
            flow.setPhysics(physics);
            run(flow, 3);
            assertNull(flow.seating());
            float x = flow.get("app-7").x, y = flow.get("app-7").y, fromX = flow.get("app-1").x, fromY = flow.get("app-1").y;
            flow.grab("app-1");
            for (int i = 1; i <= 20; i++) {
                flow.drag(fromX + (x - fromX) * i / 20, fromY + (y - fromY) * i / 20, 1 / 60f);
                run(flow, 1 / 60f);
            }
            flow.release(0, 0);
            assertTrue(flow.consumeReseat());
            assertFalse(flow.consumeReseat());
            run(flow, 4);
            assertEquals(x, flow.get("app-1").x, 3);
            assertEquals(y, flow.get("app-1").y, 3);
            apart(flow, 12);
            List<String> order = flow.seating();
            assertEquals(12, order.stream().distinct().count());
            assertEquals("app-1", order.get(7));
            // The saved order gives the same picture, without a jump.
            float[] before = places(flow, 12);
            flow.sync(order);
            run(flow, 1);
            assertNull(flow.seating());
            assertArrayEquals(before, places(flow, 12), 2);
        }
    }

    @Test public void aThrowInOrderOnlyBounces() {
        Flow flow = scene(12, false);
        flow.setFormation(Flow.ORDER);
        run(flow, 2);
        flow.grab("app-1");
        flow.drag(flow.get("app-7").x, flow.get("app-7").y, 1 / 60f);
        flow.release(1200, 300);
        assertFalse(flow.consumeReseat());
        run(flow, 4);
        assertNull(flow.seating());
    }

    @Test public void aSceneWithoutAnimationsGoesStraightToItsPlaces() {
        Flow flow = scene(14, false);
        run(flow, 3);
        flow.setPhysics(false);
        flow.rest();
        assertTrue(flow.isSleeping());
        apart(flow, 14);
    }

    @Test public void theThumbStillBringsAStillHomeCloser() {
        Flow flow = scene(9, false);
        flow.setPhysics(false);
        run(flow, 1);
        float top = flow.get("app-0").y;
        assertTrue(flow.setCeiling(.46f));
        run(flow, 2);
        assertTrue(flow.get("app-0").y > .46f * 780 && flow.isSleeping());
        apart(flow, 9);
        assertTrue(flow.setCeiling(0));
        run(flow, 2);
        assertEquals(top, flow.get("app-0").y, .5f);
    }

    @Test public void theDrawerMakesRoomForAKeyboardAndComesBack() {
        for (boolean physics : new boolean[]{true, false}) for (float from : new float[]{0, 700}) {
            Flow flow = scene(100, true);
            flow.setPhysics(physics);
            flow.catchStream(200, 400);
            flow.pullStream(-from, 200, 400, true);
            flow.releaseStream(0);
            run(flow, 1);
            int first = flow.firstVisible();
            float[] before = places(flow, 100);
            int seen = 0;
            for (int i = 0; i < 100; i++) if (before[2*i + 1] > 0 && before[2*i + 1] < 420) seen++;

            flow.setDense(true);
            flow.resize(384, 420);
            float jump = 0;
            float[] last = places(flow, 100);
            for (int f = 0; f < 60; f++) {
                run(flow, 1 / 60f);
                float[] now = places(flow, 100);
                for (int i = 0; i < 100; i++) if (now[2*i + 1] > 0 && now[2*i + 1] < flow.sight() && last[2*i + 1] > 0 && last[2*i + 1] < flow.sight())
                    jump = Math.max(jump, (float) Math.hypot(now[2*i] - last[2*i], now[2*i + 1] - last[2*i + 1]));
                last = now;
            }
            // Some cross half the screen in a quarter of a second. A jump would take one frame.
            assertTrue("They travel, they do not jump: " + jump, jump < 60);
            assertEquals(420, flow.sight(), 0);
            run(flow, 1);
            assertEquals("The first row stays", first, flow.firstVisible(), 4);
            int inside = 0;
            for (int i = 0; i < 100; i++) if (flow.get("app-" + i).y > 0 && flow.get("app-" + i).y < 420) inside++;
            assertTrue(inside + " instead of " + seen, inside >= seen * 1.3f);
            // The last app can still be reached above the keyboard.
            float at = flow.scrolled();
            flow.seek("app-99", true);
            run(flow, 2);
            assertTrue(flow.get("app-99").y < 420 - 26);
            flow.seek("app-0", true);
            run(flow, 2);
            flow.catchStream(200, 200);
            flow.pullStream(-at, 200, 200, true);
            flow.releaseStream(0);

            flow.setDense(false);
            flow.resize(384, 780);
            run(flow, 2);
            assertEquals(from, flow.scrolled(), .6f);
            assertEquals(780, flow.sight(), 0);
            float[] after = places(flow, 100);
            for (int i = 0; i < before.length; i++) if (before[i / 2 * 2 + 1] > 0 && before[i / 2 * 2 + 1] < 780)
                assertEquals("app-" + i / 2, before[i], after[i], 24);
        }
    }

    @Test public void theIconsFeelAGentlePushButASleepingPileDoesNotWake() {
        Flow free = scene(8, false);
        run(free, 2);
        float vx = free.get("app-3").velocityX();
        free.push(20, 0);
        assertTrue(free.get("app-3").velocityX() > vx + 14);
        Flow order = scene(8, false);
        order.setFormation(Flow.ORDER);
        run(order, 6);
        assertTrue(order.isSleeping());
        order.push(20, 0);
        assertTrue(order.isSleeping());
    }
}
