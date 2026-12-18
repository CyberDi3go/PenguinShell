// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

/** Widgets, shortcuts and favourites share one collision grid and the same release physics. */
public final class WidgetMotionTest {
    private static final String APP = "org.example.app0";
    private static final List<String> WIDGETS = List.of(
            "@widget/clock", "@widget/ram", "@widget/cpu", "@widget/battery",
            "@widget/temperature", "@widget/previous", "@widget/play", "@widget/next",
            "@widget/provider/1", "@widget/provider/2");
    private static final List<String> IDS = ids();

    private static List<String> ids() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 12; i++) ids.add("org.example.app" + i);
        ids.addAll(List.of("terminal", "debian", "wrench", "find", "drawer"));
        ids.addAll(WIDGETS);
        return ids;
    }

    private static Flow home(boolean gravity) {
        Flow flow = new Flow();
        flow.resize(390, 844);
        flow.setSize(80);
        flow.setGravity(gravity);
        flow.sync(IDS);
        return flow;
    }

    private static void checkField(Flow flow, float width, float height) {
        for (int i = 0; i < IDS.size(); i++) {
            Flow.Item a = flow.get(IDS.get(i));
            assertNotNull(a);
            float r = a.size / 2;
            assertTrue(r > 0 && r <= 40);
            assertTrue(a.x >= r && a.x <= width - r && a.y >= r && a.y <= height - r);
            for (int j = 0; j < i; j++) {
                Flow.Item b = flow.get(IDS.get(j));
                if (Math.hypot(a.x - b.x, a.y - b.y) < r + b.size / 2 - .1f)
                    fail(IDS.get(i) + " overlaps " + IDS.get(j) + " at " + width + " x " + height);
            }
        }
    }

    @Test public void refreshingArtworkCannotRestartTheFlightOrChangeTheHeldBody() {
        Flow flow = home(false);
        flow.grab("@widget/clock");
        flow.release(400, -250, 8, 12);
        flow.step(.02f, .02f, 0, 0, false);
        Flow.Item clock = flow.get("@widget/clock");
        float x = clock.x, y = clock.y, vx = clock.velocityX(), vy = clock.velocityY(), angle = clock.a;
        assertTrue(Math.hypot(vx, vy) > 100);
        flow.grab("@widget/provider/2");
        // New widget readings or artwork have new object identities but unchanged keys.
        List<String> refreshed = new ArrayList<>();
        for (String id : IDS) refreshed.add(new String(id));
        flow.sync(refreshed);
        assertSame(clock, flow.get("@widget/clock"));
        assertEquals(x, clock.x, 0);
        assertEquals(y, clock.y, 0);
        assertEquals(vx, clock.velocityX(), 0);
        assertEquals(vy, clock.velocityY(), 0);
        assertEquals(angle, clock.a, 0);
        flow.release(-600, 0);
        assertEquals(-600f, flow.get("@widget/provider/2").velocityX(), .01f);
        assertEquals(vx, clock.velocityX(), 0);
    }

    @Test public void eachWidgetAndAppCanBeDraggedHeldAndThrownIndividually() {
        List<String> targets = new ArrayList<>(WIDGETS);
        targets.add(APP);
        for (String target : targets) {
            Flow flow = home(false);
            Flow.Item item = flow.get(target);
            float x = item.x + (item.x < 195 ? 14 : -14);
            float y = item.y + (item.y < 422 ? 14 : -14);
            flow.grab(target);
            flow.drag(x, y, .06f);
            flow.kick(120, -150);
            for (int i = 1; i <= 8; i++) {
                flow.step(1f / 60, i / 60f, 0, 0, false);
                assertEquals(x, item.x, .001f);
                assertEquals(y, item.y, .001f);
                assertEquals(0, item.velocityX(), 0);
                assertEquals(0, item.velocityY(), 0);
            }
            Flow.Item other = flow.get(target.equals(APP) ? "@widget/clock" : APP);
            float ox = other.velocityX(), oy = other.velocityY();
            float vx = x < 195 ? 420 : -420, vy = y < 422 ? 250 : -250;
            flow.release(vx, vy);
            assertEquals(vx, item.velocityX(), .01f);
            assertEquals(vy, item.velocityY(), .01f);
            assertEquals(ox, other.velocityX(), 0);
            assertEquals(oy, other.velocityY(), 0);
            flow.step(1f / 120, .15f, 0, 0, false);
            assertTrue((item.x - x) * vx + (item.y - y) * vy > 0);
            checkField(flow, 390, 844);
        }
    }

    @Test public void widgetsExchangeMomentumWithAppsAndWithOtherWidgets() {
        for (String[] pair : new String[][]{
                {"@widget/clock", APP}, {APP, "@widget/play"}, {"@widget/provider/1", "@widget/ram"}}) {
            Flow flow = home(true);
            flow.resize(900, 1100);
            // Lay out a clear lane above the other 25 bodies in the same grid.
            int n = 0;
            for (String id : IDS) {
                Flow.Item p = flow.get(id);
                if (id.equals(pair[0]) || id.equals(pair[1])) {
                    p.x = id.equals(pair[0]) ? 220 : 360;
                    p.y = 110;
                } else {
                    p.x = 100 + (n % 5) * 150;
                    p.y = 300 + (n / 5) * 150;
                    n++;
                }
            }
            flow.resetMotion();
            flow.grab(pair[0]);
            flow.release(850, 0);
            for (int i = 1; i <= 8; i++) flow.step(1f / 60, i / 60f, 0, 0, false);
            Flow.Item source = flow.get(pair[0]), hit = flow.get(pair[1]);
            assertTrue(hit.velocityX() > 400);
            assertTrue(hit.velocityX() > source.velocityX());
            assertTrue(hit.impactStrength() > 0 && source.impactStrength() > 0);
            assertTrue(flow.consumeImpact() > 400);
            checkField(flow, 900, 1100);
        }
    }

    @Test public void mixedPileSettlesAndKeepsItsBoundsThroughResizeAndRefresh() {
        for (int hz : new int[]{15, 30, 60}) {
            Flow flow = home(true);
            for (int[] viewport : new int[][]{{390, 844}, {310, 540}, {844, 390}, {390, 844}}) {
                int w = viewport[0], h = viewport[1];
                flow.resize(w, h);
                checkField(flow, w, h);
                for (int i = 0; i < 12 * hz && !flow.isSleeping(); i++) {
                    flow.step(1f / hz, (float) i / hz, 0, 1, false);
                    checkField(flow, w, h);
                }
                assertTrue("Idle widgets must let the launcher sleep", flow.isSleeping());
                Flow.Item cpu = flow.get("@widget/cpu");
                float x = cpu.x, y = cpu.y;
                flow.sync(new ArrayList<>(IDS));
                flow.step(1f / hz, 13, 0, 1, false);
                assertTrue(flow.isSleeping());
                assertEquals(x, cpu.x, 0);
                assertEquals(y, cpu.y, 0);
                flow.grab("@widget/cpu");
                flow.release(0, -450);
                assertFalse(flow.isSleeping());
                assertTrue(cpu.velocityY() < -400);
            }
        }
    }
}
