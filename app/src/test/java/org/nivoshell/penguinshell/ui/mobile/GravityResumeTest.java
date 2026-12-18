// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public final class GravityResumeTest {
    private static float fallTime(int hz, float slope, float intensity) {
        Flow flow = new Flow();
        flow.resize(390, 844);
        flow.setSize(80);
        flow.setGravity(true);
        flow.setIntensity(intensity);
        String id = "@widget/cpu";
        flow.sync(List.of(id));
        flow.grab(id);
        // The centre hits either wall 49 dp from the edge. Fall exactly 600 dp.
        flow.drag(195, slope > 0 ? 195 : 649);
        flow.release(0, 0);
        flow.consumeImpact();
        for (int i = 1; i <= 2 * hz; i++) {
            flow.step(1f / hz, (float) i / hz, 0, slope, false);
            if (flow.consumeImpact() > 0) {
                assertTrue(flow.get(id).velocityY() * slope < 0);
                return (float) i / hz;
            }
        }
        throw new AssertionError("Missing wall impact at " + hz + " Hz");
    }

    @Test public void fullTiltCrossesSixHundredDpInAboutEightTenthsOfASecond() {
        for (int hz : new int[]{15, 30, 60, 90, 120}) {
            float normal = fallTime(hz, 1, 1);
            assertEquals(.82f, normal, .02f + 1f / hz);
            assertEquals(normal, fallTime(hz, -1, 1), 1f / hz);
            assertTrue(fallTime(hz, .5f, 1) > normal);
            assertTrue(fallTime(hz, 1, .6f) > normal);
            assertTrue(fallTime(hz, 1, 1.4f) < normal);
        }
    }

    @Test public void wallPressureDoesNotKeepAnIdleCornerRendering() {
        float tx = .3f, ty = (float) Math.sqrt(1 - tx * tx);
        for (int count : new int[]{8, 29, 60, 200}) {
            List<String> ids = new ArrayList<>();
            for (int i = 0; i < count; i++) ids.add("app" + i);
            for (int hz : new int[]{15, 60, 90}) {
                Flow flow = new Flow();
                flow.resize(390, 844);
                flow.setSize(80);
                flow.setGravity(true);
                flow.setIntensity(1.4f);
                flow.sync(ids);
                for (int i = 0; i < 10 * hz && !flow.isSleeping(); i++) {
                    flow.step(1f / hz, (float) i / hz, tx, ty, false);
                }
                assertTrue(count + " discs at " + hz + " Hz", flow.isSleeping());
                assertEquals(0, flow.consumeImpact(), 0);
                flow.step(1f / hz, 11, -tx, -ty, false);
                assertFalse(flow.isSleeping());
            }
        }
    }

    private static Flow sleeping() {
        Flow flow = new Flow();
        flow.resize(360, 768);
        flow.setGravity(true);
        flow.sync(List.of("a"));
        flow.rebaseTilt(0, -1);
        for (int i = 0; i < 780; i++) flow.step(1f / 60, i / 60f, 0, -1, false);
        assertTrue(flow.isSleeping());
        assertTrue(flow.get("a").y < 45);
        return flow;
    }

    @Test public void delayedReadingsDoNotWakeAnUnchangedPhone() {
        Flow flow = sleeping();
        float y = flow.get("a").y;
        TiltInput input = new TiltInput();
        for (int i = 0; i < 120; i++) {
            // A long gap starts a fresh accelerometer series.
            input.sample(500_000_000L * i, 0, 0, -9.81f, 0);
            assertTrue(input.rebased);
            flow.rebaseTilt(input.tx, input.ty);
            flow.step(.08f, 13 + i * .5f, input.tx, input.ty, false);
            assertTrue(flow.isSleeping());
            assertEquals(y, flow.get("a").y, 0);
            assertEquals(0, flow.consumeImpact(), 0);
        }
        input.sample(61_000_000_000L, 0, 0, 9.81f, 0);
        flow.rebaseTilt(input.tx, input.ty);
        assertFalse(flow.isSleeping());
        for (int i = 0; i < 600; i++) flow.step(1f / 60, 74 + i / 60f, input.tx, input.ty, false);
        assertTrue(flow.get("a").y > 723);
        assertTrue(flow.isSleeping());
    }

    @Test public void successiveSmallRebasesStillDetectATurnAndFlatScreen() {
        Flow flow = sleeping();
        for (int i = 1; i <= 3; i++) flow.rebaseTilt(.003f * i, -1);
        assertTrue(flow.isSleeping());
        flow.rebaseTilt(.015f, -1);
        assertFalse(flow.isSleeping());
        flow = sleeping();
        flow.rebaseTilt(0, 0);
        assertFalse(flow.isSleeping());
    }
}
