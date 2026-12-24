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

    /** Going past the resting shape once is what makes it feel alive. More than that is jelly. */
    @Test public void theShapeRebounds() {
        float[] past = new float[2];
        for (int style = 0; style < 2; style++) {
            Squash skin = new Squash();
            float peak = 0;
            for (int i = 0; i < 120; i++) {
                skin.press(.2f, 1, 0);
                skin.advance(1 / 120f, style == 0);
                peak = Math.max(peak, skin.amount(1));
            }
            float rest = skin.amount(1);
            assertTrue(rest > .15f);
            past[style] = peak / rest;
        }
        assertTrue("calm " + past[0], past[0] > 1.02f && past[0] < 1.3f);
        assertTrue("lively " + past[1], past[1] > past[0]);
    }

    @Test public void aBlowWobblesLessInTheCalmStyle() {
        float[] widest = new float[2];
        for (int style = 0; style < 2; style++) {
            Flow flow = flow(1, style == 0);
            flow.grab("app-0");
            flow.drag(192, 400, 1 / 60f);
            flow.release(1500, 0, 0, 0);
            for (int i = 0; i < 120; i++) {
                run(flow, 1);
                widest[style] = Math.max(widest[style], flow.get("app-0").skin.amount(1));
            }
            run(flow, 480);
            assertEquals("It settles", 0, flow.get("app-0").skin.amount(1), .01f);
        }
        assertTrue("calm " + widest[0] + ", lively " + widest[1], widest[0] > .01f && widest[0] < widest[1]);
    }

    @Test public void everySoundIsShortAndQuiet() {
        for (CollisionSound.Cue cue : CollisionSound.Cue.values()) {
            short[] tone = CollisionSound.tone(cue);
            assertTrue(cue.name(), tone.length < CollisionSound.RATE / 4);
            assertEquals(cue.name(), 0, tone[0]);
            assertEquals(cue.name(), 0, tone[tone.length - 1], 4);
            int peak = 0;
            for (short s : tone) peak = Math.max(peak, Math.abs(s));
            assertTrue(cue + " " + peak, peak > 8000 && peak < 28000);
        }
        assertTrue(CollisionSound.volume(0) > 0 && CollisionSound.volume(9000) <= .33f);
    }
}
