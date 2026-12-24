// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Standalone JVM timing probe. Compile this file together with Flow.java, Squash.java and
 * run its main method against each revision on the same host and JDK.
 * The simulation advances at 60 Hz. Thread CPU times exclude setup and the
 * final state check. They do not measure screen refresh, GPU or battery use.
 *
 * Kept out of JUnit because timings are unreliable CI assertions.
 */
public final class FlowBenchmark {
    private static final ThreadMXBean CLOCK = ManagementFactory.getThreadMXBean();

    private enum Scenario { DRIFT, SHAKE, GRAVITY_AND_DRAG }

    private static void advance(Flow flow, List<String> ids, Scenario scenario, int frames) {
        for (int frame = 0; frame < frames; ++frame) {
            float t = frame / 60f;
            if (scenario == Scenario.SHAKE && frame % 28 == 0) {
                flow.kick(frame % 56 == 0 ? 650 : -650, -910);
            }
            if (scenario == Scenario.GRAVITY_AND_DRAG && frame % 61 == 0) {
                flow.grab(ids.get(frame % ids.size()));
                flow.drag(140, 370);
                flow.release(-1250, 900);
            }
            float tx = scenario == Scenario.GRAVITY_AND_DRAG ? (float) Math.sin(t * .93) : 0;
            flow.step(1f / 60, t, tx, .74f, false);
        }
    }

    private static int pose(Flow flow, List<String> ids) {
        int hash = 1;
        for (String id : ids) {
            Flow.Item p = flow.get(id);
            hash = 31 * hash + Float.floatToIntBits(p.x);
            hash = 31 * hash + Float.floatToIntBits(p.y);
            hash = 31 * hash + Float.floatToIntBits(p.a);
        }
        return hash;
    }

    private static void measure(List<String> ids, Scenario scenario) {
        // Keep big drawers tractable without shortening the home drift test.
        int frames = 100_000 / ids.size();
        long[] samples = new long[11];
        int reference = 0;
        for (int run = -10; run < samples.length; ++run) {
            Flow flow = new Flow();
            flow.resize(360, 800);
            flow.setGravity(scenario == Scenario.GRAVITY_AND_DRAG);
            flow.sync(ids);
            long start = CLOCK.getCurrentThreadCpuTime();
            advance(flow, ids, scenario, frames);
            long elapsed = CLOCK.getCurrentThreadCpuTime() - start;
            int state = pose(flow, ids);
            if (run < 0) {
                reference = state;
            } else {
                if (state != reference) throw new AssertionError("Inconsistent final pose");
                samples[run] = elapsed;
            }
        }
        Arrays.sort(samples);
        double medianUs = samples[samples.length / 2] / (1000.0 * frames);
        System.out.printf(Locale.ROOT, "%3d icons  %-16s  %8.3f us CPU/step  pose=%08x%n",
                ids.size(), scenario, medianUs, reference);
    }

    public static void main(String[] args) {
        if (!CLOCK.isCurrentThreadCpuTimeSupported()) {
            throw new UnsupportedOperationException("Run with a JDK supporting thread CPU time");
        }
        if (!CLOCK.isThreadCpuTimeEnabled()) CLOCK.setThreadCpuTimeEnabled(true);
        for (int count : new int[]{12, 72, 300}) {
            List<String> ids = new ArrayList<>();
            for (int i = 0; i < count; ++i) ids.add("app-" + i);
            for (Scenario scenario : Scenario.values()) measure(ids, scenario);
        }
    }
}
