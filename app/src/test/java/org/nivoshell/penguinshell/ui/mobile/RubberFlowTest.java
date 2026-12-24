// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.*;

/** Rubber contacts, arrangements and the gestures on the background. */
public final class RubberFlowTest {
    private float clock = 1;

    private static List<String> ids(int n) {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < n; i++) ids.add("app-" + i);
        return ids;
    }

    private static Flow flow(int n, float softness) {
        Flow flow = new Flow();
        flow.resize(384, 780);
        flow.setSize(80);
        flow.setSoftness(softness);
        flow.sync(ids(n));
        return flow;
    }

    private void run(Flow flow, int frames) {
        for (int i = 0; i < frames; i++) flow.step(1 / 120f, clock += 1 / 120f, 0, 0, false);
    }

    private static void inside(Flow flow, int n) {
        for (int i = 0; i < n; i++) {
            Flow.Item p = flow.get("app-" + i);
            float r = p.size * .5f;
            assertTrue(Float.isFinite(p.x) && Float.isFinite(p.y) && Float.isFinite(p.a));
            assertTrue(p.x >= r && p.x <= 384 - r && p.y >= r && p.y <= 780 - r);
            float amount = p.skin.amount(1);
            assertTrue(amount >= 0 && amount <= Squash.MAX);
            assertTrue(p.skin.shrink() > .8f && p.skin.shrink() <= 1);
        }
    }

    @Test public void randomDragsNeverLeaveTheScreenOrStayOverlapped() {
        Random random = new Random(7);
        for (int n : new int[]{2, 5, 11, 16, 20, 55}) {
            Flow flow = flow(n, 1);
            for (int round = 0; round < 12; round++) {
                String id = "app-" + random.nextInt(n);
                flow.grab(id);
                for (int leg = 0; leg < 5; leg++) {
                    Flow.Item p = flow.get(id);
                    float x = p.x, y = p.y, tx = random.nextFloat() * 460 - 38, ty = random.nextFloat() * 860 - 40;
                    for (int s = 1; s <= 24; s++) {
                        flow.drag(x + (tx - x) * s / 24, y + (ty - y) * s / 24, 1 / 120f);
                        run(flow, 1);
                        inside(flow, n);
                    }
                }
                flow.release(random.nextFloat() * 2000 - 1000, random.nextFloat() * 2000 - 1000);
                run(flow, 60);
                for (int i = 0; i < n; i++) for (int j = 0; j < i; j++) {
                    Flow.Item a = flow.get("app-" + i), b = flow.get("app-" + j);
                    float gap = (float) Math.hypot(a.x - b.x, a.y - b.y);
                    assertTrue(n + " icons, gap " + gap + " of " + a.size, gap > a.size * .97f);
                }
            }
        }
    }

    @Test public void rigidIconsDoNotGiveWayAtTheWall() {
        for (float softness : new float[]{0, .8f}) {
            Flow flow = flow(2, softness);
            Flow.Item a = flow.get("app-0"), b = flow.get("app-1");
            a.x = 49; a.y = 400;
            b.x = 200; b.y = 401;
            flow.grab("app-1");
            for (int s = 1; s <= 60; s++) {
                flow.drag(200 - 95 * s / 60f, 401, 1 / 120f);
                run(flow, 1);
            }
            run(flow, 30);
            double gap = Math.hypot(a.x - b.x, a.y - b.y);
            if (softness == 0) assertTrue(gap > a.size * .97);
            else {
                assertTrue("Squeezed to " + gap, gap < a.size * .8);
                assertTrue(a.skin.amount(softness) > .12f);
                // The free axis runs along the wall.
                assertEquals(Math.PI / 2, Math.abs(a.skin.axis()), .2);
            }
        }
    }

    @Test public void arrangementsSettleInsideWithoutTouching() {
        for (int n : new int[]{1, 4, 9, 16, 27, 55}) {
            for (int formation : new int[]{Flow.ORDER, Flow.ORBIT}) {
                Flow flow = flow(n, .8f);
                run(flow, 30);
                flow.setFormation(formation);
                assertTrue(flow.isArranged());
                run(flow, 900);
                inside(flow, n);
                assertEquals(formation == Flow.ORDER, flow.isSleeping());
                for (int i = 0; i < n; i++) for (int j = 0; j < i; j++) {
                    Flow.Item a = flow.get("app-" + i), b = flow.get("app-" + j);
                    assertTrue(Math.hypot(a.x - b.x, a.y - b.y) > a.size * .97);
                }
                flow.setFormation(Flow.FREE);
                assertFalse(flow.isArranged() || flow.isSleeping());
            }
        }
    }

    @Test public void anIconReturnsToItsPlaceInTheGrid() {
        Flow flow = flow(8, .8f);
        flow.setFormation(Flow.ORDER);
        run(flow, 600);
        Flow.Item p = flow.get("app-3");
        float x = p.x, y = p.y;
        flow.grab("app-3");
        for (int s = 1; s <= 30; s++) {
            flow.drag(x + (300 - x) * s / 30, y + (650 - y) * s / 30, 1 / 120f);
            run(flow, 1);
        }
        flow.release(300, -200);
        run(flow, 600);
        assertEquals(x, p.x, 2);
        assertEquals(y, p.y, 2);
        assertTrue(flow.isSleeping());
    }

    @Test public void theMagnetGathersAndAWavePushesOutwardsAndEnds() {
        Flow flow = flow(8, .8f);
        run(flow, 10);
        float before = spread(flow, 8);
        flow.attract(192, 390);
        run(flow, 240);
        assertTrue(spread(flow, 8) < before);
        assertTrue(spread(flow, 8) < 130);
        flow.stopAttracting();
        flow.wave(192, 390, 1200);
        run(flow, 60);
        assertTrue(spread(flow, 8) > 170);
        run(flow, 400);
        assertEquals(0, flow.waveCount());
        inside(flow, 8);
        for (int i = 0; i < 40; i++) flow.wave(192, 390, 5000);
        run(flow, 400);
        inside(flow, 8);
        assertEquals(0, flow.waveCount());
    }

    private static float spread(Flow flow, int n) {
        float sum = 0;
        for (int i = 0; i < n; i++) sum += Math.hypot(flow.get("app-" + i).x - 192, flow.get("app-" + i).y - 390);
        return sum / n;
    }

    @Test public void invalidInputsAreIgnored() {
        Flow flow = flow(3, .5f);
        flow.setSoftness(Float.NaN);
        flow.setFormation(9);
        flow.attract(Float.NaN, 3);
        flow.wave(1, 1, Float.POSITIVE_INFINITY);
        flow.wave(1, 1, -4);
        flow.wobble("missing", 1);
        assertFalse(flow.isArranged());
        assertEquals(0, flow.waveCount());
        run(flow, 60);
        inside(flow, 3);
    }

    @Test public void aSquashHasNoDirectionAndRecovers() {
        Squash left = new Squash(), right = new Squash(), even = new Squash();
        for (int i = 0; i < 60; i++) {
            left.press(.2f, 1, 0);
            right.press(.2f, -1, 0);
            even.press(.2f, 1, 0);
            even.press(.2f, 0, 1);
            left.advance(1 / 60f);
            right.advance(1 / 60f);
            even.advance(1 / 60f);
        }
        assertEquals(left.amount(1), right.amount(1), 0);
        assertEquals(.2f, left.amount(1), .02f);
        // Perpendicular presses leave a smaller circle.
        assertEquals(0, even.amount(1), .001f);
        assertTrue(even.shrink() < .97f);
        for (int i = 0; i < 120; i++) left.advance(1 / 60f);
        assertEquals(0, left.amount(1), 0);
        assertEquals(1, left.shrink(), 0);
    }

    @Test public void sparksReuseAFixedPoolAndGoOut() {
        Sparks sparks = new Sparks();
        for (int i = 0; i < 30; i++) sparks.burst(100, 100, 4000);
        assertEquals(Sparks.CAP, sparks.count());
        for (int i = 0; i < sparks.count(); i++) assertTrue(sparks.heat(i) > 0 && sparks.heat(i) <= 1);
        for (int i = 0; i < 40; i++) sparks.advance(1 / 60f);
        assertEquals(0, sparks.count());
    }

    @Test public void nothingEntersTheStripOfTheLargeClock() {
        for (int formation : new int[]{Flow.FREE, Flow.ORDER, Flow.ORBIT}) for (int n : new int[]{4, 16, 40}) {
            Flow flow = flow(n, .8f);
            flow.setFormation(formation);
            run(flow, 120);
            flow.setCeiling(200);
            flow.grab("app-1");
            for (int s = 0; s < 40; s++) { flow.drag(190, 600 - 20 * s, 1 / 120f); run(flow, 1); }
            flow.release(0, -2400, 0, 0);
            run(flow, 900);
            inside(flow, n);
            for (int i = 0; i < n; i++) {
                Flow.Item a = flow.get("app-" + i);
                assertTrue(formation + "/" + n + ": " + a.y, a.y - a.size * .5f >= 199.9f);
                for (int j = 0; j < i; j++) {
                    Flow.Item b = flow.get("app-" + j);
                    assertTrue(Math.hypot(a.x - b.x, a.y - b.y) > .8f * a.size);
                }
            }
            flow.setCeiling(0);
            run(flow, 60);
            inside(flow, n);
        }
    }

    @Test public void aClockNeverTakesHalfOfAShortScreen() {
        Flow flow = flow(6, .8f);
        flow.resize(780, 300);
        flow.setCeiling(200);
        flow.grab("app-0");
        flow.drag(300, 0, 1 / 60f);
        run(flow, 30);
        assertTrue(flow.get("app-0").y < 100);
    }
}
