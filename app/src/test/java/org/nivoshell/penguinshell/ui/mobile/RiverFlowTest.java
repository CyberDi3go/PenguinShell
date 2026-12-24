// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** The drawer: one continuous stream of live icons. */
public final class RiverFlowTest {
    private float clock;

    private static List<String> ids(int n) {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < n; i++) ids.add("app-" + i);
        return ids;
    }

    private static Flow river(int n, boolean calm) {
        Flow flow = new Flow();
        flow.resize(356, 780);
        flow.setSize(60);
        flow.setSoftness(.35f);
        flow.setCalm(calm);
        flow.setRiver(true);
        flow.sync(ids(n));
        return flow;
    }

    private void run(Flow flow, float seconds) {
        for (int i = 0; i < seconds * 60; i++) {
            flow.advanceStream(1 / 60f, false);
            flow.step(1 / 60f, clock += 1 / 60f, 0, 0, false);
        }
    }

    private static void apart(Flow flow, int n, float share) {
        for (int i = 0; i < n; i++) {
            Flow.Item a = flow.get("app-" + i);
            assertTrue("x " + a.x, a.x >= a.size * .5f && a.x <= 356 - a.size * .5f);
            for (int j = 0; j < i; j++) {
                Flow.Item b = flow.get("app-" + j);
                double d = Math.hypot(a.x - b.x, a.y - b.y);
                assertTrue(i + "/" + j + ": " + d, d > share * a.size);
            }
        }
    }

    @Test public void everyIconHasRoomKeepsItsOrderAndNeverStops() {
        for (boolean calm : new boolean[]{true, false}) for (int n : new int[]{1, 3, 20, 100, 500}) {
            Flow flow = river(n, calm);
            float before = flow.get("app-0").x;
            float travel = 0;
            for (int s = 0; s < 120; s++) {
                run(flow, 1 / 15f);
                travel += Math.abs(flow.get("app-0").x - before);
                before = flow.get("app-0").x;
                apart(flow, Math.min(n, 60), 1.07f);
            }
            assertTrue("travel " + travel, travel > 6);
            for (int i = 7; i < n; i++) assertTrue(flow.get("app-" + i).y > flow.get("app-" + (i - 7)).y + 100);
        }
    }

    @Test public void theStreamFollowsTheFingerThenGlidesAndStops() {
        Flow flow = river(120, true);
        assertFalse(flow.canScroll(-1));
        for (int i = 0; i < 20; i++) { flow.pullStream(-12, 200, 500 - 12 * i, false); run(flow, 1 / 60f); }
        assertEquals(240, flow.scrolled(), .01f);
        flow.releaseStream(-2000);
        run(flow, .1f);
        assertTrue(flow.hasFastMotion());
        run(flow, 4);
        assertEquals(240 + 2000 / 2.1f, flow.scrolled(), 30);
        assertFalse(flow.advanceStream(1 / 60f, false));
        apart(flow, 120, 1.07f);
        assertFalse(flow.catchStream(100, 100));
        flow.releaseStream(-3000);
        run(flow, .1f);
        assertTrue(flow.catchStream(100, 100));
    }

    @Test public void bothEndsResistAndReturnOnce() {
        for (int end : new int[]{1, -1}) {
            Flow flow = river(60, true);
            if (end < 0) { flow.seek("app-59", true); run(flow, 2); assertFalse(flow.canScroll(1)); }
            float rest = flow.scrolled();
            for (int i = 0; i < 60; i++) { flow.pullStream(end * 10, 200, 300, false); run(flow, 1 / 60f); }
            assertTrue(Math.abs(flow.scrolled() - rest) > 80 && Math.abs(flow.scrolled() - rest) < 175);
            assertEquals(end > 0, flow.pulled() > 80);
            flow.releaseStream(end * 4000);
            float far = 0;
            for (int i = 0; i < 180; i++) { run(flow, 1 / 60f); far = Math.max(far, -end * (rest - flow.scrolled()) ); }
            assertEquals(rest, flow.scrolled(), .01f);
            assertTrue("overshoot " + far, far < 340);
        }
    }

    @Test public void aFastScrollNeverPilesTheIconsUp() {
        for (boolean calm : new boolean[]{true, false}) {
            Flow flow = river(200, calm);
            for (int pass = 0; pass < 6; pass++) {
                flow.catchStream(200, 600);
                for (int i = 0; i < 10; i++) {
                    flow.pullStream(pass % 2 == 0 ? -45 : 45, 200, 600, false);
                    run(flow, 1 / 60f);
                    apart(flow, 200, .96f);
                }
                flow.releaseStream(pass % 2 == 0 ? -6000 : 6000);
                for (int i = 0; i < 40; i++) { run(flow, 1 / 60f); apart(flow, 200, .96f); }
            }
        }
    }

    @Test public void aDraggedIconPushesTheOthersAndComesHome() {
        Flow flow = river(80, true);
        run(flow, 1);
        float homeX = flow.get("app-9").x, homeY = flow.get("app-9").y;
        float x = flow.get("app-12").x, y = flow.get("app-12").y, pushed = 0;
        flow.grab("app-9");
        for (int i = 0; i <= 30; i++) {
            flow.drag(homeX + (x - homeX) * i / 30, homeY + (y - homeY) * i / 30, 1 / 60f);
            run(flow, 1 / 60f);
            pushed = Math.max(pushed, (float) Math.hypot(flow.get("app-12").x - x, flow.get("app-12").y - y));
        }
        assertTrue("pushed " + pushed, pushed > 30);
        flow.release(1500, -900, 0, 0);
        run(flow, 5);
        assertEquals(homeX, flow.get("app-9").x, 14);
        assertEquals(homeY, flow.get("app-9").y, 14);
        apart(flow, 80, 1.07f);
    }

    @Test public void theMagnetGathersOnlyWhatIsClose() {
        Flow flow = river(80, true);
        run(flow, .5f);
        float far = flow.get("app-0").y;
        flow.attract(180, 520);
        run(flow, 1.5f);
        int close = 0;
        for (int i = 0; i < 80; i++) {
            Flow.Item p = flow.get("app-" + i);
            if (Math.hypot(p.x - 180, p.y - 520) < 130) close++;
        }
        assertTrue("close " + close, close >= 7);
        assertEquals(far, flow.get("app-0").y, 14);
        flow.stopAttracting();
        run(flow, 4);
        apart(flow, 80, 1.07f);
    }

    @Test public void aLetterBringsItsFirstIconToTheTop() {
        Flow flow = river(150, true);
        flow.seek("app-70", true);
        run(flow, 1.5f);
        assertEquals(42, flow.get("app-70").y, 12);
        int first = flow.firstVisible();
        assertTrue("first " + first, first <= 70 && first > 65);
        flow.seek("app-70", false);
        assertFalse(flow.advanceStream(1 / 60f, false));
        flow.seek("app-149", true);
        run(flow, 2);
        assertTrue(flow.get("app-149").y < 780 - 32);
        assertFalse(flow.canScroll(1));
    }

    @Test public void aFilterKeepsTheIconsAndStartsAtTheTop() {
        Flow flow = river(150, true);
        flow.seek("app-100", true);
        run(flow, 2);
        flow.rewind();
        flow.sync(List.of("app-3", "app-101", "app-140"));
        run(flow, 2);
        assertEquals(0, flow.scrolled(), 0);
        for (String id : List.of("app-3", "app-101", "app-140")) assertEquals(42, flow.get(id).y, 90);
        flow.resize(356, 420);
        run(flow, 1);
        assertEquals(42, flow.get("app-3").y, 12);
    }

    @Test public void withoutMotionTheStreamStillMovesInOnePiece() {
        Flow flow = river(90, true);
        float gap = flow.get("app-20").y - flow.get("app-10").y;
        flow.pullStream(-300, 200, 400, true);
        flow.releaseStream(-1500);
        while (flow.advanceStream(1 / 60f, true)) { }
        assertTrue(flow.scrolled() > 600);
        assertEquals(gap, flow.get("app-20").y - flow.get("app-10").y, .01f);
    }

    /** Every icon of a full screen is back in the row and column that its place in the list gives it. */
    private static void inPlace(Flow flow, int n, int columns) {
        for (int i = 0; i < n; i++) {
            Flow.Item p = flow.get("app-" + i);
            int pair = i % (2 * columns - 1), row = i / (2 * columns - 1) * 2 + (pair < columns ? 0 : 1);
            Flow.Item first = flow.get("app-0");
            assertEquals("row of " + i, first.y + row * 96, p.y, 26);
        }
    }

    @Test public void nothingStaysJammedAfterAShakeAThrowOrANewSize() {
        for (boolean calm : new boolean[]{true, false}) {
            Flow flow = river(28, calm);
            run(flow, .5f);
            inPlace(flow, 28, 4);
            for (int i = 0; i < 8; i++) { flow.kick(i % 2 == 0 ? 2200 : -1800, i % 3 == 0 ? 1900 : -2100); run(flow, .12f); }
            run(flow, 5);
            inPlace(flow, 28, 4);
            for (int from = 0; from < 28; from += 5) {
                flow.grab("app-" + from);
                flow.drag(60 + 9 * from, 700 - 20 * from, 1 / 60f);
                run(flow, .2f);
                flow.release(-1800, 1500, 0, 0);
                run(flow, .3f);
            }
            run(flow, 5);
            inPlace(flow, 28, 4);
            flow.resize(700, 400);
            run(flow, .2f);
            flow.resize(356, 780);
            run(flow, 1);
            inPlace(flow, 28, 4);
        }
    }
}
