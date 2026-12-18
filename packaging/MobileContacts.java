// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import java.util.List;
import java.util.Locale;

/**
 * Compare oblique impacts at different render cadences. Each rate uses the
 * same initial conditions and 200 ms of simulation, without a wall or an
 * external force. This measures consistency, not a device's frame rate.
 */
public final class MobileContacts {
    private static Flow.Item run(float fraction, int offset, int hz) {
        Flow world = new Flow();
        world.resize(1600, 1800);
        world.sync(List.of("a", "b"));
        world.setGravity(true);
        Flow.Item a = world.get("a"), b = world.get("b");
        world.grab("a");
        world.release(1600, 0);
        world.grab("b");
        world.release(0, 0);
        b.x = 700 + offset * .71f;
        b.y = 500;
        a.x = 550;
        a.y = b.y - fraction * (a.size * 1.16f);
        for (int i = 0; i < hz / 5; i++) world.step(1f / hz, (float)i / hz, 0, 0, false);
        return b;
    }

    public static void main(String[] args) {
        double sum = 0, max = 0;
        int n = 0, missed = 0;
        int[] rates = {15, 30, 60, 90, 120};
        for (float dy : new float[]{.15f, .4f, .55f, .725f, .835f, .96f, .99f}) {
            for (int offset = 0; offset < 80; offset++) {
                Flow.Item reference = run(dy, offset, 240);
                for (int hz : rates) {
                    Flow.Item target = run(dy, offset, hz);
                    if (Math.hypot(target.x - (700 + offset * .71f), target.y - 500) < .001) missed++;
                    double distance = Math.hypot(target.x - reference.x, target.y - reference.y);
                    sum += distance;
                    max = Math.max(max, distance);
                    n++;
                }
            }
        }
        System.out.printf(Locale.ROOT, "%d tests, %d misses, mean %.4f dp, max %.4f dp%n", n, missed, sum/n, max);
        if (missed != 0 || !Double.isFinite(max) || max > 1) {
            throw new AssertionError("Skipped or inconsistent contact");
        }
    }
}
