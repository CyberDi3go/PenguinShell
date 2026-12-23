// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

/** A distant extra favorite must not change any contact in the original group. */
public final class FlowSeparationTest {
    private static Flow scene(int count) {
        Flow flow = new Flow();
        flow.resize(1400, 1000);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) ids.add("app-" + i);
        flow.sync(ids);
        flow.resetMotion();
        for (int i = 0; i < count; i++) {
            Flow.Item item = flow.get(ids.get(i));
            item.x = 100 + 72 * i;
            item.y = i < 3 ? 250 : 800;
        }
        return flow;
    }

    @Test public void slowDriftInvalidatesTheEmptyNeighborCacheBeforeAChainReaction() {
        // Five discs use direct checks. Adding one distant disc also exercises
        // the cached path, with identical masses, headings and start centers.
        Flow reference = scene(5), actual = scene(6);
        for (Flow f : new Flow[]{reference, actual}) {
            f.grab("app-0");
            f.release(84, 0);
            f.grab("app-2");
            f.release(-78, 0);
        }
        boolean impacted = false;
        for (int k = 0; k < 180; k++) {
            reference.step(1f / 120, k / 120f, 0, 0, false);
            actual.step(1f / 120, k / 120f, 0, 0, false);
            float speed = reference.consumeImpact();
            assertEquals(speed, actual.consumeImpact(), 0f);
            impacted |= speed > 0;
            for (int i = 0; i < 5; i++) {
                Flow.Item a = reference.get("app-" + i), b = actual.get("app-" + i);
                assertEquals(a.x, b.x, 0f);
                assertEquals(a.y, b.y, 0f);
                assertEquals(a.a, b.a, 0f);
                assertEquals(a.velocityX(), b.velocityX(), 0f);
                assertEquals(a.velocityY(), b.velocityY(), 0f);
            }
        }
        assertTrue("The scenario must include a real contact", impacted);
    }

    @Test public void repeatedFrozenFramesClearFeedbackAndAllowFreshContactsAfterResume() {
        Flow flow = scene(16);
        Flow.Item p = flow.get("app-0");
        flow.grab("app-0");
        flow.drag(0, 250);
        assertTrue(p.impactStrength() > 0);
        for (int frame = 0; frame < 5; frame++) {
            flow.step(1f / 60, frame / 60f, 0, 0, true);
            flow.drag(frame % 2 == 0 ? 1400 : 0, 250);
            assertEquals(0, p.impactStrength(), 0);
            assertEquals(0, flow.consumeImpact(), 0);
        }
        flow.step(1f / 60, .1f, 0, 0, false);
        flow.drag(0, 250);
        assertTrue(flow.consumeImpact() > 0);
        assertTrue(p.impactStrength() > 0);
    }
}
