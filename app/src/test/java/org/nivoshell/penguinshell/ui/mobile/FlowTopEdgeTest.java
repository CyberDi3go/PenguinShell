// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import java.util.ArrayList;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

/** The app view owns the inset. Cutouts are local dp rectangles. */
public final class FlowTopEdgeTest {
    private static Flow one() {
        Flow f = new Flow();
        f.resize(360, 780);
        f.sync(Collections.singletonList("a"));
        f.setGravity(true);
        return f;
    }

    private static void clearOf(Flow.Item p, float[] rects) {
        float r = p.size / 2;
        assertTrue(p.x >= r && p.x <= 360 - r && p.y >= r && p.y <= 780 - r);
        for (int i = 0; i < rects.length; i += 4) {
            float dx = Math.max(0, Math.max(rects[i] - p.x, p.x - rects[i + 2]));
            float dy = Math.max(0, Math.max(rects[i + 1] - p.y, p.y - rects[i + 3]));
            assertTrue(Math.hypot(dx, dy) >= r - .001f);
        }
    }

    @Test public void togglingOnlyChangesTheCeilingAndKeepsTheGesture() {
        Flow f = one();
        Flow.Item p = f.get("a");
        float size = p.size;
        f.grab("a");
        f.drag(100, 0);
        assertEquals(size / 2 + 9, p.y, .001f);
        f.setTopEdge(true, null);
        f.drag(100, -500);
        assertEquals(size / 2, p.y, .001f);
        f.setTopEdge(true, new float[0]);
        f.drag(-80, 800);
        assertEquals(size / 2 + 9, p.x, .001f);
        assertEquals(780 - size / 2 - 9, p.y, .001f);
        f.drag(100, 0);
        f.consumeImpact();
        f.setTopEdge(false, new float[]{0, 0, 220, 40});
        assertEquals(size / 2 + 9, p.y, .001f);
        assertEquals(size, p.size, 0);
        assertEquals(0, f.consumeImpact(), 0);
    }

    @Test public void multipleCamerasAndAFreeGapRespectActualBounds() {
        Flow f = one();
        Flow.Item p = f.get("a");
        float[] rects = {0, 0, 32, 25, 150, 0, 175, 25, 187, 0, 212, 25, 265, 50, 295, 74};
        f.setTopEdge(true, rects.clone());
        f.grab("a");
        for (int x = 0; x <= 360; x += 2) {
            f.drag(x, 0);
            clearOf(p, rects);
            if (x == 100 || x == 280) assertEquals(p.size / 2, p.y, .001f);
        }
        f.setTopEdge(true, new float[]{Float.NaN, 0, 180, 34, 900, 0, 300, 10, 123});
        f.drag(150, -10);
        assertEquals(p.size / 2, p.y, .001f);
    }

    @Test public void glancingCameraContactDeflectsAndReportsOneNormalImpulse() {
        Flow f = one();
        float[] rect = {160, 4, 200, 30};
        f.setTopEdge(true, rect);
        Flow.Item p = f.get("a");
        f.grab("a");
        f.drag(148, 88);
        f.release(0, -1200);
        f.step(.04f, .04f, 0, 0, false);
        clearOf(p, rect);
        assertTrue(p.velocityX() < -100);
        assertTrue(p.impactX() > .1f && p.impactY() < -.5f);
        assertTrue(f.consumeImpact() > 300);
        assertEquals(0, f.consumeImpact(), 0);
    }

    @Test public void aNewCutoutOnlyMovesIconsInItsWayAndReleasesOnRemoval() {
        Flow f = one();
        Flow.Item p = f.get("a");
        f.setTopEdge(true, null);
        f.grab("a");
        f.drag(180, 0);
        f.release(0, 0);
        float[] rect = {134, 0, 226, 32};
        f.setTopEdge(true, rect);
        rect[3] = 90;
        assertEquals(32 + p.size / 2, p.y, .001f);
        assertEquals(0, f.consumeImpact(), 0);
        for (int i = 0; i < 300; i++) {
            f.setTopEdge(true, new float[]{134, 0, 226, 32});
            f.step(1f / 60, i / 60f, 0, -1, false);
        }
        assertTrue(f.isSleeping());
        assertEquals(32 + p.size / 2, p.y, .001f);
        f.setTopEdge(true, null);
        assertFalse(f.isSleeping());
        for (int i = 0; i < 300; i++) f.step(1f / 60, 5 + i / 60f, 0, -1, false);
        assertEquals(p.size / 2, p.y, .001f);
    }

    @Test public void upsideDownPileSleepsAndRollsPastTheCameraOnAQuarterTurn() {
        Flow f = new Flow();
        float[] rect = {155, 0, 205, 34};
        f.setTopEdge(true, rect);
        f.resize(360, 780);
        ArrayList<String> ids = new ArrayList<>();
        for (int i = 0; i < 9; i++) ids.add("app-" + i);
        f.sync(ids);
        f.setGravity(true);
        for (int stage = 0; stage <= 1; stage++) {
            for (int i = 0; i < 720; i++) {
                f.step(1f / 60, 12 * stage + i / 60f, stage, stage - 1, false);
                for (String id : ids) clearOf(f.get(id), rect);
                if (f.isSleeping()) break;
            }
            assertTrue(f.isSleeping());
            for (String id : ids) {
                Flow.Item p = f.get(id);
                if (stage == 0) assertTrue(p.y < 160);
                else assertTrue(p.x > 240);
            }
        }
    }
}
