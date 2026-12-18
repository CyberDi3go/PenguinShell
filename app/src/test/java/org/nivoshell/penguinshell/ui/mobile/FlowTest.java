// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.*;

/** Pure JVM checks in logical dp. No sensors, display, or wall clock required. */
public final class FlowTest {
    private static List<String> ids(int favorites) {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < favorites; i++) ids.add("app-" + i);
        ids.addAll(Arrays.asList("terminal", "debian", "wrench", "drawer"));
        return ids;
    }

    private static float[] pose(Flow flow, List<String> ids) {
        float[] result = new float[ids.size() * 4];
        int i = 0;
        for (String id : ids) {
            Flow.Item item = flow.get(id);
            result[i++] = item.x;
            result[i++] = item.y;
            result[i++] = item.a;
            result[i++] = item.size;
        }
        return result;
    }

    private static void verify(Flow flow, List<String> ids, int width, int height) {
        float size = flow.get(ids.get(0)).size;
        assertTrue(size > 0 && size <= 100);
        for (int i = 0; i < ids.size(); i++) {
            Flow.Item a = flow.get(ids.get(i));
            assertEquals(size, a.size, 0f);
            assertTrue(Math.abs(a.a) <= 3.142f);
            assertTrue(Math.min(a.x, width - a.x) >= size / 2);
            assertTrue(Math.min(a.y, height - a.y) >= size / 2);
            for (int j = 0; j < i; j++) {
                Flow.Item b = flow.get(ids.get(j));
                if (Math.hypot(a.x - b.x, a.y - b.y) < size) {
                    fail(ids.get(i) + " overlaps " + ids.get(j) + " on " + width + "x" + height);
                }
            }
        }
    }

    @Test public void wideNarrowAndCrowdedLayoutsFitEveryCircle() {
        int[][] screens = {{320,320}, {360,780}, {780,360}, {360,240}, {1024,1024},
                {320,1400}, {1400,320}, {87,64}, {432,936}};
        Flow flow = new Flow();
        flow.setSize(72);
        for (int count : new int[]{0, 7, 12, 13, 51, 176, 496}) {
            List<String> ids = ids(count);
            flow.sync(ids);
            for (int[] screen : screens) {
                flow.resize(screen[0], screen[1]);
                verify(flow, ids, screen[0], screen[1]);
            }
        }
        assertTrue(flow.get("drawer").size < 30);
        flow.sync(ids(0));
        assertEquals(72, flow.get("drawer").size, 0f);
        flow.setSize(32);
        assertEquals(32, flow.get("drawer").size, 0f);
    }

    @Test public void everyControlDriftsGentlyEvenWithoutSensorsOrFavorites() {
        Flow flow = new Flow();
        List<String> ids = ids(0);
        flow.sync(ids);
        float[] before = pose(flow, ids);
        for (int i = 0; i < 180; i++) flow.step(1f/60, i/60f, 0, 0, false);
        for (int i = 0; i < ids.size(); i++) {
            Flow.Item p = flow.get(ids.get(i));
            double distance = Math.hypot(p.x - before[4*i], p.y - before[4*i + 1]);
            assertTrue(ids.get(i), distance > 12 && distance < 55);
        }
    }

    @Test public void aFlickTransfersMomentumToTheNextIconAndBouncesAtTheWall() {
        Flow flow = new Flow();
        flow.resize(360, 780);
        flow.sync(Arrays.asList("drawer", "target"));
        Flow.Item source = flow.get("drawer"), target = flow.get("target");
        target.x = 220;
        target.y = 120;
        flow.grab("target");
        flow.release(0, 0);
        source.x = 70;
        source.y = 120;
        flow.grab("drawer");
        flow.release(1450, 0);
        flow.step(.1f, .1f, 0, 0, false);
        assertTrue(source.x < 190 && target.x > 240);
        flow.step(.05f, .15f, 0, 0, false);
        assertTrue(target.x > 285);
        flow.step(.1f, .25f, 0, 0, false);
        assertTrue(target.x < 280);
    }

    @Test public void dragPinsOnlyTheSelectedDiscAndSweepsAcrossOtherIcons() {
        Flow flow = new Flow();
        flow.resize(420, 820);
        List<String> ids = Arrays.asList("drawer", "other");
        flow.sync(ids);
        Flow.Item a = flow.get("drawer"), b = flow.get("other");
        a.x = 70;
        a.y = 120;
        b.x = 210;
        b.y = 130;
        flow.grab("drawer");
        flow.drag(307, 120);
        assertTrue(Math.hypot(b.x - 210, b.y - 130) > 25);
        flow.kick(1000, 1000);
        flow.step(.1f, .1f, 0, 0, false);
        assertEquals(307, a.x, 0f);
        assertEquals(120, a.y, 0f);
        flow.drag(-1000, 10000);
        verify(flow, ids, 420, 820);
        flow.release(600, -900);
        flow.step(.08f, .18f, 0, 0, false);
        assertTrue(a.x > 65 && a.y < 740);
    }

    @Test public void draggingAcrossTheFloorDoesNotTrapIconsAgainstTheWall() {
        Flow flow = new Flow();
        List<String> ids = ids(12);
        flow.resize(360, 780);
        flow.sync(ids);
        flow.setGravity(true);
        for (int i = 0; i < 320; i++) flow.step(1f/60, i/60f, 0, .8f, false);
        flow.grab("app-0");
        for (int i = 0; i < 200; i++) {
            float x = 180 + 180 * (float) Math.cos(.16 * i);
            float y = 725 + 125 * (float) Math.sin(.11 * i);
            flow.drag(x, y);
            flow.step(1f/60, 6 + i/60f, 0, .8f, false);
            verify(flow, ids, 360, 780);
        }
    }

    @Test public void gravitySettlesSleepsThenWakesAndRollsDownhill() {
        Flow flow = new Flow();
        List<String> ids = ids(8);
        flow.resize(360, 780);
        flow.sync(ids);
        flow.setGravity(true);
        for (int i = 0; i < 600 && !flow.isSleeping(); i++) flow.step(1f/60, i/60f, 0, 1, false);
        assertTrue(flow.isSleeping());
        verify(flow, ids, 360, 780);
        float meanX = 0;
        for (String id : ids) {
            assertTrue(flow.get(id).y > 560);
            meanX += flow.get(id).x;
        }
        float[] resting = pose(flow, ids);
        flow.step(.1f, 10, .004f, .996f, false);
        assertArrayEquals(resting, pose(flow, ids), 0);
        flow.step(.1f, 10.1f, 1, .1f, false);
        assertFalse(flow.isSleeping());
        boolean rolled = false;
        for (int i = 0; i < 60; i++) {
            flow.step(1f/60, 10.1f + i/60f, 1, .1f, false);
            for (String id : ids) if (Math.abs(flow.get(id).a) > .3f) rolled = true;
        }
        float shifted = 0;
        for (String id : ids) shifted += flow.get(id).x;
        assertTrue(rolled);
        assertTrue(shifted > meanX + 40 * ids.size());
        flow.setGravity(false);
        assertFalse(flow.isSleeping());
    }

    @Test public void aQuarterTurnRollsAFlushRowOntoTheNewEdge() {
        for (int hz : new int[]{15, 60, 120}) {
            for (int diameter : new int[]{44, 60}) {
                for (int from : new int[]{-1, 1}) for (int to : new int[]{-1, 1}) {
                    quarterTurn(hz, diameter, from, to, true);
                    quarterTurn(hz, diameter, from, to, false);
                }
            }
        }
    }

    private static void quarterTurn(int hz, int diameter, int from, int to, boolean portrait) {
        int width = portrait ? 360 : 616, height = portrait ? 616 : 360;
        List<String> icons = ids(1);
        Flow flow = new Flow();
        flow.resize(width, height);
        flow.setSize(diameter);
        flow.setGravity(true);
        flow.sync(icons);
        // Touching a wall exactly leaves no transverse component in the normal.
        float inset = 9 + diameter * .5f;
        for (int i = 0; i < icons.size(); i++) {
            String id = icons.get(i);
            Flow.Item item = flow.get(id);
            flow.grab(id);
            flow.release(0, 0);
            float along = inset + i * diameter * 1.16f;
            float across = from < 0 ? inset : 616 - inset;
            item.x = portrait ? along : across;
            item.y = portrait ? across : along;
        }
        advance(flow, hz, 2, portrait ? 0 : from, portrait ? from : 0);
        assertTrue(flow.isSleeping());
        advance(flow, hz, 12, portrait ? to : 0, portrait ? 0 : to);
        assertTrue(flow.isSleeping());
        verify(flow, icons, width, height);
        for (String id : icons) {
            Flow.Item item = flow.get(id);
            float edge = to < 0 ? inset : 360 - inset;
            assertEquals("Stuck after turning at " + hz, edge, portrait ? item.x : item.y, 1);
        }
        assertEquals(0, flow.consumeImpact(), 0);
    }

    @Test public void aCrowdedRowCanUnfoldDuringASlowTurn() {
        // Only five 60 dp circles fit along this screen's short edge.
        Flow flow = new Flow();
        List<String> icons = ids(2);
        flow.resize(360, 616);
        flow.setSize(60);
        flow.setGravity(true);
        flow.sync(icons);
        advance(flow, 60, 10, 0, 1);
        assertTrue(flow.isSleeping());
        for (int i = 1; i <= 120; i++) {
            double theta = Math.PI * i / 240;
            flow.step(1f / 60, i / 60f, (float) -Math.sin(theta), (float) Math.cos(theta), false);
            verify(flow, icons, 360, 616);
        }
        advance(flow, 60, 10, -1, 0);
        assertTrue(flow.isSleeping());
        for (String id : icons) assertEquals(39, flow.get(id).x, 1);
        verify(flow, icons, 360, 616);
    }

    @Test public void shakeDirectionAndSensorRebaseAreIndependentOfInitialOrientation() {
        Flow left = new Flow(), right = new Flow();
        List<String> ids = ids(0);
        left.sync(ids);
        right.sync(ids);
        left.rebaseTilt(-.6f, .9f);
        right.rebaseTilt(.6f, -.9f);
        left.step(.05f, .05f, -.6f, .9f, false);
        right.step(.05f, .05f, .6f, -.9f, false);
        assertArrayEquals(pose(left, ids), pose(right, ids), 0);
        left.kick(-960, 0);
        right.kick(960, 0);
        left.step(.05f, .1f, -.6f, .9f, false);
        right.step(.05f, .1f, .6f, -.9f, false);
        for (String id : ids) assertTrue(left.get(id).x + 25 < right.get(id).x);
    }

    @Test public void denseDrawerRemainsSelectableAfterRepeatedShakesAndRotation() {
        Flow flow = new Flow();
        List<String> ids = ids(126);
        flow.resize(360, 780);
        flow.sync(ids);
        Random random = new Random(38);
        for (int i = 0; i < 300; i++) {
            if (i == 100) flow.setGravity(true);
            if (i == 200) flow.resize(780, 360);
            if (i % 37 == 0) flow.kick(random.nextFloat()*2200 - 1100, random.nextFloat()*2200 - 1100);
            flow.step(i % 2 == 0 ? 1f/30 : 1f/90, i/45f, (float) Math.cos(.014*i), .6f, false);
            if (i % 5 == 0) verify(flow, ids, i < 200 ? 360 : 780, i < 200 ? 780 : 360);
        }
    }

    @Test public void frozenSceneCannotAccumulateImpulsesAndBadSamplesAreIgnored() {
        List<String> ids = ids(9);
        Flow actual = new Flow(), reference = new Flow();
        actual.sync(ids);
        reference.sync(ids);
        actual.resize(0, 0);
        actual.resize(Float.POSITIVE_INFINITY, 320);
        actual.resize(640, Float.NaN);
        actual.setSize(Float.NaN);
        actual.kick(Float.POSITIVE_INFINITY, Float.NaN);
        actual.step(.02f, Float.NaN, 1, 1, false);
        actual.step(-1, 1, 1, 1, false);
        actual.step(.02f, 1, 1, 1, true);
        actual.kick(1200, 1300);
        actual.step(120f, 120f, Float.NaN, Float.NEGATIVE_INFINITY, false);
        reference.step(.1f, 120f, 0, 0, false);
        assertArrayEquals(pose(reference, ids), pose(actual, ids), 0f);
        verify(actual, ids, 432, 936);
    }

    @Test public void editingFavoritesKeepsIdentitiesAndRejectsBadListsAtomically() {
        Flow flow = new Flow();
        List<String> ids = ids(9);
        flow.sync(ids);
        Flow.Item terminal = flow.get("terminal");
        Flow.Item unchanged = flow.get("app-2");
        ids.remove("app-1");
        flow.sync(ids);
        assertNull(flow.get("app-1"));
        assertSame(unchanged, flow.get("app-2"));
        ids.add(0, "another-app");
        flow.sync(ids);
        flow.resize(936, 432);
        verify(flow, ids, 936, 432);
        assertSame(terminal, flow.get("terminal"));
        float[] original = pose(flow, ids);
        assertThrows(IllegalArgumentException.class, () -> flow.sync(Arrays.asList("same", "same")));
        assertThrows(IllegalArgumentException.class, () -> flow.sync(Arrays.asList("app", null)));
        assertArrayEquals(original, pose(flow, ids), 0f);
    }

    private static Flow centered(boolean gravity) {
        Flow flow = new Flow();
        flow.resize(400, 800);
        flow.sync(Arrays.asList("drawer"));
        flow.setGravity(gravity);
        flow.grab("drawer");
        flow.drag(200, 400, .02f);
        flow.release(0, 0);
        return flow;
    }

    private static void advance(Flow flow, int hz, int seconds, float tx, float ty) {
        for (int i = 0; i < hz * seconds; i++) flow.step(1f / hz, (float) i / hz, tx, ty, false);
    }

    @Test public void invertingThePhoneKeepsEvenAShallowDownhillSlopeAtTheTop() {
        for (int hz : new int[]{20, 60, 120}) {
            Flow flow = centered(true);
            Flow.Item p = flow.get("drawer");
            advance(flow, hz, 7, 0, 1);
            assertTrue(p.y > 750);
            advance(flow, hz, 9, 0, -.18f);
            assertTrue("Inverted at " + hz, p.y < 50);
            advance(flow, hz, 12, 0, -.04f);
            assertTrue(p.y < 50);
            assertTrue(flow.isSleeping());
            advance(flow, hz, 5, 0, 0);
            assertTrue("No virtual force when level", p.y < 50);
            advance(flow, hz, 9, 0, .18f);
            assertTrue(p.y > 750);
        }
    }

    @Test public void gravityHasNoPreferredScreenAxisAndFlatMeansNoForce() {
        Flow still = centered(true);
        advance(still, 60, 3, 0, 0);
        assertEquals(400, still.get("drawer").y, .001f);
        assertTrue(still.isSleeping());

        for (int sign : new int[]{-1, 1}) {
            Flow horizontal = centered(true), vertical = centered(true);
            for (int i = 0; i < 30; i++) {
                horizontal.step(1f / 60, i / 60f, sign * .25f, 0, false);
                vertical.step(1f / 60, i / 60f, 0, sign * .25f, false);
            }
            Flow.Item x = horizontal.get("drawer"), y = vertical.get("drawer");
            assertEquals(400, x.y, .001f);
            assertEquals(200, y.x, .001f);
            assertEquals(x.x - 200, y.y - 400, .005f);
            assertTrue((x.x - 200) * sign > 15);
        }
    }

    @Test public void aFaceOnImpactExpandsAroundTheCentroidWithoutScreenDownMomentum() {
        Flow flow = new Flow();
        flow.resize(600, 800);
        List<String> ids = ids(0);
        flow.sync(ids);
        for (int i = 0; i < 4; i++) {
            Flow.Item item = flow.get(ids.get(i));
            flow.grab(ids.get(i));
            flow.release(0, 0);
            item.x = (i % 2 == 0) ? 200 : 400;
            item.y = (i < 2) ? 300 : 500;
        }
        flow.kickNormal(1000);
        flow.step(.05f, .05f, 0, 0, false);
        float meanX = 0, meanY = 0;
        for (String id : ids) {
            Flow.Item p = flow.get(id);
            assertTrue(Math.hypot(p.x - 300, p.y - 400) > 180);
            meanX += p.x / 4;
            meanY += p.y / 4;
        }
        assertEquals(300, meanX, .1f);
        assertEquals(400, meanY, .1f);
    }

    @Test public void motionIntensityChangesForcesWithoutSnappingPositions() {
        Flow slow = centered(false), fast = centered(false);
        slow.setIntensity(.6f);
        fast.setIntensity(1.4f);
        assertEquals(slow.get("drawer").x, fast.get("drawer").x, 0);
        assertEquals(slow.get("drawer").y, fast.get("drawer").y, 0);
        for (Flow f : Arrays.asList(slow, fast)) {
            f.grab("drawer");
            f.release(600, 0);
            f.step(.1f, .1f, 0, 0, false);
        }
        assertTrue(fast.get("drawer").x > slow.get("drawer").x + 25);
        float x = fast.get("drawer").x;
        fast.setIntensity(Float.NaN);
        fast.setIntensity(.6f);
        assertEquals(x, fast.get("drawer").x, 0);
        assertEquals(slow.get("drawer").size, fast.get("drawer").size, 0);
    }

    @Test public void aFastBankShotCoversTheSameDistanceAcrossDisplayRefreshRates() {
        float reference = 0;
        for (int hz : new int[]{120, 90, 60, 30, 20}) {
            Flow flow = centered(false);
            flow.grab("drawer");
            flow.release(1450, 0);
            for (int i = 0; i < hz * 3 / 10; i++) flow.step(1f / hz, i / (float) hz, 0, 0, false);
            Flow.Item item = flow.get("drawer");
            if (hz == 120) reference = item.x;
            assertTrue(item.x < 260);
            assertEquals("Frame rate " + hz, reference, item.x, 3);
            assertEquals(400, item.y, 3);
        }
    }

    @Test public void sleepingDrawerWakesForSmallSustainedTilts() {
        Flow flow = centered(true);
        flow.setIntensity(.6f);
        advance(flow, 30, 2, 0, 0);
        assertTrue(flow.isSleeping());
        advance(flow, 30, 4, -.018f, 0);
        assertTrue(flow.get("drawer").x < 180);
        assertEquals(400, flow.get("drawer").y, .01f);
    }

    @Test public void invertedDensePileStaysAtThePhysicalBottom() {
        Flow flow = new Flow();
        List<String> ids = ids(196);
        flow.resize(360, 780);
        flow.sync(ids);
        flow.setGravity(true);
        advance(flow, 60, 9, 0, 1);
        assertTrue(flow.isSleeping());
        advance(flow, 60, 9, 0, -1);
        float meanY = 0;
        for (String id : ids) meanY += flow.get(id).y / ids.size();
        assertTrue(meanY < 320);
        assertTrue(flow.isSleeping());
        verify(flow, ids, 360, 780);
    }

    @Test public void squeezingTheDrawerIntoACornerDoesNotStackOneIconOnAnother() {
        List<String> all = new ArrayList<>();
        for (int i = 0; i < 100; i++) all.add("app-" + i);
        Flow flow = new Flow();
        flow.resize(360, 780);
        flow.sync(all);
        flow.setIntensity(.6f);
        flow.grab("app-0");
        for (int i = 0; i < 300; i++) {
            float t = i * (1f / 60);
            flow.drag(180 + 180 * (float) Math.cos(5.4 * t),
                    400 + 410 * (float) Math.sin(6.91 * t), 1f / 60);
            flow.step(1f / 60, t, (float) Math.sin(.92f * t), (float) Math.cos(.92f * t), false);
            verify(flow, all, 360, 780);
        }
    }

    @Test public void contactIndexSurvivesSceneChangesAndOutOfOrderTiming() {
        Flow flow = new Flow();
        flow.resize(300, 610);
        for (int n : new int[]{20, 200, 0, 40, 350, 5, 120}) {
            List<String> ids = ids(n);
            flow.sync(ids);
            flow.setGravity(n % 2 == 0);
            flow.grab("drawer");
            flow.drag(290, 40, Float.NaN);
            flow.release(2500, -1800);
            flow.kickNormal(1300);
            for (float dt : new float[]{0, .000001f, .01f, .08f, .033f, .001f, .02f}) {
                flow.step(dt, 1, .2f, -.8f, false);
            }
            verify(flow, ids, 300, 610);
        }
    }

    @Test public void aShallowDiagonalKeepsRollingAfterReachingTheFirstWall() {
        for (int hz : new int[]{15, 30, 60, 120}) {
            Flow flow = centered(true);
            flow.grab("drawer");
            flow.drag(0, 800, .05f);
            flow.release(0, 0);
            // Seven degrees of tilt at a 45-degree bearing, already on the left wall.
            advance(flow, hz, 14, -.08617464f, -.08617464f);
            Flow.Item p = flow.get("drawer");
            assertEquals(32, p.x, 1);
            assertEquals("Along the nearer wall at " + hz, 32, p.y, 1);
            assertTrue(flow.isSleeping());
        }
    }

    @Test public void powerSaverCadenceHandlesInversionAtBothMotionExtremes() {
        for (float intensity : new float[]{.6f, 1.4f}) {
            Flow flow = new Flow();
            List<String> all = ids(8);
            flow.resize(400, 800);
            flow.sync(all);
            flow.setIntensity(intensity);
            flow.setGravity(true);
            advance(flow, 15, 10, 0, 1);
            advance(flow, 15, 10, 0, -1);
            assertTrue(flow.isSleeping());
            verify(flow, all, 400, 800);
            for (String id : all) assertTrue(flow.get(id).y < 240);
            float[] resting = pose(flow, all);
            advance(flow, 15, 120, .002f, -.998f);
            assertArrayEquals(resting, pose(flow, all), 0);
        }
    }

    @Test public void onlyAnIncomingWallHitReportsItsNormalSpeedOnce() {
        Flow flow = centered(false);
        Flow.Item p = flow.get("drawer");
        p.x = 360;
        flow.grab("drawer");
        flow.release(920, 0);
        assertEquals(0, flow.consumeImpact(), 0);
        flow.step(1f/60, .01f, 0, 0, false);
        float speed = flow.consumeImpact();
        assertTrue(speed > 800 && speed < 920);
        assertEquals(0, flow.consumeImpact(), 0);
        flow.step(1f/60, .03f, 0, 0, false);
        assertEquals(0, flow.consumeImpact(), 0);
    }

    @Test public void headOnContactsUseRelativeApproachSpeedWithoutCountingSolverPasses() {
        Flow flow = new Flow();
        flow.sync(Arrays.asList("a", "b"));
        Flow.Item a = flow.get("a"), b = flow.get("b");
        a.x = 100;
        b.x = 170;
        a.y = b.y = 340;
        flow.grab("a");
        flow.release(650, 0);
        flow.grab("b");
        flow.release(-850, 0);
        flow.step(1f / 60, .01f, 0, 0, false);
        float speed = flow.consumeImpact();
        assertTrue(speed > 1300 && speed <= 1500);
        assertEquals(0, flow.consumeImpact(), 0);
        flow.step(1f / 60, .03f, 0, 0, false);
        assertEquals(0, flow.consumeImpact(), 0);
    }

    @Test public void aSweepReportsTheStrongestHitAndSlidingAlongAWallIsQuiet() {
        Flow flow = centered(false);
        flow.grab("drawer");
        flow.drag(500, 400, .02f);  // fast right wall hit
        flow.drag(340, 750, .1f);
        flow.drag(340, 810, .1f);   // gentler floor hit
        flow.step(1f / 60, .01f, 0, 0, false);
        assertEquals(850, flow.consumeImpact(), .1f);
        assertEquals(0, flow.consumeImpact(), 0);
        flow.drag(120, 810, .03f);
        flow.drag(120, 900, .03f);
        assertEquals(0, flow.consumeImpact(), 0);
        flow.release(0, 900); // already touching the floor
        flow.step(1f / 60, .03f, 0, 0, false);
        assertEquals(0, flow.consumeImpact(), 0);
    }

    @Test public void aDragCanHitAnotherIconBetweenTwoTouchSamples() {
        Flow flow = new Flow();
        flow.sync(Arrays.asList("a", "b"));
        Flow.Item a = flow.get("a"), b = flow.get("b");
        a.x = 60;
        b.x = 180;
        a.y = 290;
        b.y = 300;
        flow.grab("a");
        flow.drag(270, 290, .03f);
        flow.step(1f / 60, .01f, 0, 0, false);
        assertTrue(flow.consumeImpact() > 500);
        assertEquals(0, flow.consumeImpact(), 0);
    }

    @Test public void fittingResumingAndFreezingNeverReplayContacts() {
        Flow flow = centered(false);
        flow.get("drawer").x = 360;
        flow.grab("drawer");
        flow.release(1800, 0);
        flow.setSize(100); // clips an outward-moving center while fitting
        assertEquals(0, flow.consumeImpact(), 0);
        flow.grab("drawer");
        flow.drag(0, 400);
        flow.resize(440, 900);
        assertEquals(0, flow.consumeImpact(), 0);
        flow.grab("drawer");
        flow.drag(500, 400);
        flow.rebaseTilt(0, 0);
        assertEquals(0, flow.consumeImpact(), 0);
        flow.drag(0, 400);
        flow.step(.02f, .02f, 0, 0, true);
        assertEquals(0, flow.consumeImpact(), 0);
    }

    @Test public void restingPressureAndIdleDriftDoNotRequestFeedback() {
        Flow flow = new Flow();
        flow.sync(ids(8));
        for (int i = 0; i < 1200; i++) {
            flow.step(1f / 30, i / 30f, 0, 0, false);
            assertEquals(0, flow.consumeImpact(), 0);
        }
        flow.setGravity(true);
        boolean hit = false;
        for (int i = 0; i < 900; i++) {
            flow.step(1f / 60, i / 60f, 0, -1, false);
            float speed = flow.consumeImpact();
            hit |= speed > 0;
            if (i > 600) assertEquals(0, speed, 0);
        }
        assertTrue(hit);
        assertTrue(flow.isSleeping());
    }
}
