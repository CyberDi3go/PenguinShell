// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

/** Finger offsets, contact-point friction and swept paths in logical dp. */
public final class FlowContactTest {
    private static Flow centered(float vx, float vy, float offsetY) {
        Flow flow = new Flow();
        flow.resize(400, 800);
        flow.setGravity(true);
        flow.sync(Arrays.asList("a"));
        flow.grab("a");
        flow.drag(200, 400);
        flow.release(vx, vy, 0, offsetY);
        return flow;
    }

    @Test public void offCenterThrowsCarryOppositeSpinWithoutBendingThePath() {
        Flow top = centered(680, 0, -12);
        Flow bottom = centered(680, 0, 12);
        Flow center = centered(680, 0, 0);
        for (Flow f : Arrays.asList(top, bottom, center)) {
            f.step(.08f, .08f, 0, 0, false);
            assertTrue(f.hasFastMotion());
            assertEquals(400, f.get("a").y, .001f);
            assertEquals(0, f.get("a").impactStrength(), 0);
        }
        assertEquals(0, center.get("a").a, .001f);
        assertTrue(top.get("a").a > .12f);
        assertEquals(top.get("a").a, -bottom.get("a").a, .001f);
        assertEquals(top.get("a").x, center.get("a").x, .001f);
    }

    @Test public void aSlidingBankTurnsSlipIntoSpinAndSignalsTheContactSide() {
        Flow f = centered(1200, 450, 0);
        Flow.Item p = f.get("a");
        p.x = 348;
        f.step(.03f, .03f, 0, 0, false);
        assertTrue(p.velocityX() < 0);
        assertTrue(p.velocityY() > 0 && p.velocityY() < 380);
        assertTrue(p.a < 0);
        assertTrue(p.impactStrength() > .5f && p.impactStrength() <= 1);
        assertEquals(1, p.impactX(), 0);
        assertEquals(0, p.impactY(), 0);
        assertTrue(f.consumeImpact() > 1000);
        assertEquals(0, f.consumeImpact(), 0);
        for (int i = 1; i <= 20; i++) f.step(1f / 60, i / 60f, 0, 0, false);
        assertEquals(0, p.impactStrength(), .01f);
        f.step(.02f, .4f, 0, 0, true);
        assertFalse(f.hasFastMotion());
    }

    private static Flow glancing(int hz, float offset, float ratio) {
        Flow f = new Flow();
        f.resize(1600, 1800);
        // Flat gravity mode excludes the free-flight current.
        f.setGravity(true);
        f.sync(Arrays.asList("a", "b"));
        Flow.Item a = f.get("a"), b = f.get("b");
        a.x = 550;
        b.x = 700 + offset;
        b.y = 500;
        a.y = b.y - ratio * a.size * 1.16f;
        f.grab("a");
        f.release(1600, 0);
        f.grab("b");
        f.release(0, 0);
        for (int i = 0; i < hz / 5; i++) f.step(1f / hz, (float) i / hz, 0, 0, false);
        return f;
    }

    @Test public void sweptContactsDoNotMissOrChangeDirectionAtLowRefresh() {
        for (float ratio : new float[]{.2f, .6f, .96f, .99f}) {
            for (float shift = 0; shift < 20; shift += 1.25f) {
                Flow reference = glancing(240, shift, ratio);
                for (int hz : new int[]{15, 30, 60, 90, 120}) {
                    Flow f = glancing(hz, shift, ratio);
                    Flow.Item a = f.get("a"), b = f.get("b");
                    assertTrue(b.y > 501);
                    assertEquals(reference.get("b").x, b.x, 1);
                    assertEquals(reference.get("b").y, b.y, 1);
                    assertEquals(1600 * Math.exp(-1.65 * .2), a.velocityX() + b.velocityX(), .2);
                    assertEquals(0, a.velocityY() + b.velocityY(), .01);
                    assertTrue(a.impactStrength() > 0);
                    assertEquals(a.impactStrength(), b.impactStrength(), 0);
                    assertEquals(a.impactX(), -b.impactX(), 0);
                    assertEquals(a.impactY(), -b.impactY(), 0);
                    assertEquals(ratio, a.impactY(), .001);
                }
            }
        }
    }

    @Test public void aNearMissHasNoImpulseOrVisualPulse() {
        Flow f = glancing(15, 4, 1.01f);
        assertEquals(0, f.consumeImpact(), 0);
        assertEquals(0, f.get("a").impactStrength(), 0);
        assertEquals(0, f.get("b").impactStrength(), 0);
        assertEquals(704, f.get("b").x, 0);
        assertEquals(500, f.get("b").y, 0);
    }
}
