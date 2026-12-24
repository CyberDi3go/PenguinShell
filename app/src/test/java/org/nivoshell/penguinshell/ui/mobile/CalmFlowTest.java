// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

/** The quiet style, the pages of the drawer and the optional sound. */
public final class CalmFlowTest {
    private float clock = 1;

    private static Flow flow(int n, boolean calm) {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < n; i++) ids.add("app-" + i);
        Flow flow = new Flow();
        flow.resize(384, 780);
        flow.setSize(66);
        flow.setSoftness(.35f);
        flow.setCalm(calm);
        flow.sync(ids);
        return flow;
    }

    private void run(Flow flow, int frames) {
        for (int i = 0; i < frames; i++) flow.step(1 / 120f, clock += 1 / 120f, 0, 0, false);
    }

    @Test public void theShapeNeverOvershootsWhenCalm() {
        for (boolean calm : new boolean[]{true, false}) {
            Squash skin = new Squash();
            float peak = 0;
            for (int i = 0; i < 90; i++) {
                skin.press(.2f, 1, 0);
                skin.advance(1 / 120f, calm);
                peak = Math.max(peak, skin.amount(1));
            }
            float rest = skin.amount(1);
            assertEquals(calm, peak <= rest * 1.01f);
            assertTrue(rest > .15f);
        }
    }

    @Test public void aBlowOnlyWobblesInTheLivelyStyle() {
        for (boolean calm : new boolean[]{true, false}) {
            Flow flow = flow(1, calm);
            flow.grab("app-0");
            flow.drag(192, 400, 1 / 60f);
            flow.release(1500, 0, 0, 0);
            float widest = 0;
            for (int i = 0; i < 120; i++) {
                run(flow, 1);
                widest = Math.max(widest, flow.get("app-0").skin.amount(1));
            }
            assertEquals("widest " + widest, calm, widest < .01f);
        }
    }

    @Test public void aPageKeepsItsRoomAndItsOrder() {
        for (int n : new int[]{3, 13, 24}) {
            Flow flow = flow(n, true);
            flow.setFormation(Flow.ORDER);
            flow.setShelf(24);
            run(flow, 60);
            for (int i = 1; i < n; i++) {
                Flow.Item a = flow.get("app-" + (i - 1)), b = flow.get("app-" + i);
                assertTrue(b.y > a.y + 40 || Math.abs(b.y - a.y) < 2 && b.x > a.x + 80);
                for (int j = 0; j < i; j++) {
                    Flow.Item c = flow.get("app-" + j);
                    assertTrue(Math.hypot(b.x - c.x, b.y - c.y) > 1.3 * b.size);
                }
            }
            assertEquals(48, flow.get("app-0").x, 12);
        }
    }

    @Test public void theSoundIsShortAndQuiet() {
        short[] tone = CollisionSound.tone();
        assertTrue(tone.length < CollisionSound.RATE / 8);
        assertEquals(0, tone[0]);
        assertEquals(0, tone[tone.length - 1], 4);
        int peak = 0;
        for (short s : tone) peak = Math.max(peak, Math.abs(s));
        assertTrue(peak > 8000 && peak < 28000);
        assertTrue(CollisionSound.volume(0) > 0 && CollisionSound.volume(9000) <= .33f);
    }
}
