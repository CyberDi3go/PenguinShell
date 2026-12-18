// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import java.util.ArrayList;
import java.util.Random;
import java.util.concurrent.locks.LockSupport;

/**
 * JVM endurance exercise for the real physics and accelerometer code. Does not
 * measure Android frame rates, graphics performance, hardware sensors or power.
 * Run with a duration in seconds and optionally --realtime for clock jitter.
 * Use --resume on its own to exercise long gaps in the accelerometer stream.
 */
public final class MobileEndurance {
    private static final long SECOND = 1_000_000_000L;
    private static final int[] RATES = {60, 120, 30, 90, 15, 60};
    private static final int[] COUNTS = {4, 12, 45, 80, 175, 300, 500};
    private static final float G = 9.81f;
    private final Flow scene = new Flow(), probe = new Flow();
    private final CollisionFeedback normalFeedback = new CollisionFeedback();
    private final CollisionFeedback saverFeedback = new CollisionFeedback();
    private final TiltInput input = new TiltInput(), reference = new TiltInput();
    private final ArrayList<String> ids = new ArrayList<>();
    private final Random random = new Random(39);
    private int count = 0, cycle = -1, rotation, size, nextCheck = 0;
    private long frames, kicks, changes, samples, lastSample, resting, probes;
    private long soft, firm, saver, lastNormal = -1000, lastSaver = -1000;
    private float width, height;

    private MobileEndurance() {
        for (int i = 0; i < 500; ++i) ids.add("app." + i);
        probe.resize(360, 768);
        probe.setGravity(true);
        probe.sync(ids.subList(0, 1));
    }

    private void configure(int era) {
        cycle = era;
        int n = COUNTS[era % COUNTS.length];
        rotation = (era / 2) % 4;
        width = rotation % 2 == 0 ? 360 : 825;
        height = rotation % 2 == 0 ? 825 : 360;
        count = n;
        size = 28 + random.nextInt(53);
        scene.setSize(size);
        scene.setIntensity(.6f + .8f * random.nextFloat());
        scene.resize(width, height);
        scene.sync(ids.subList(0, count));
        scene.setGravity(era % 3 != 0);
        input.reset();
        reference.reset();
        lastSample = -SECOND;
        changes++;
    }

    private static void orient(TiltInput t, long ns, int rotation, float down) {
        float z = (float) Math.sqrt(Math.max(0, G*G - down*down));
        switch (rotation) {
            case 0 -> t.sample(ns, rotation, 0, down, z);
            case 1 -> t.sample(ns, rotation, down, 0, z);
            case 2 -> t.sample(ns, rotation, 0, -down, z);
            case 3 -> t.sample(ns, rotation, -down, 0, z);
        }
    }

    private void step(long ns, float dt, int rate) {
        int era = (int) (ns / (30 * SECOND));
        if (era != cycle) configure(era);
        float time = ns * 1e-9f;
        float phase = time - 30 * cycle;
        if (ns - lastSample >= (rate <= 30 ? 60 : 21) * 1_000_000L) {
            lastSample = ns;
            samples++;
            float g = G * (.105f + .895f * ((cycle * 17) % 41) / 40f);
            orient(reference, ns, rotation, phase < 15 ? -g : g);
            if (reference.rebased) probe.rebaseTilt(reference.tx, reference.ty);
            if (phase < 9 || phase > 21) {
                orient(input, ns, rotation, phase < 9 ? -g : g);
            } else {
                double theta = 1.8 * phase + era;
                float shock = samples % 53 == 0 ? 16 : 0;
                input.sample(ns, rotation, (float) (G * Math.cos(theta)) + shock,
                    (float) (G * Math.sin(theta)), .02f * random.nextFloat());
            }
            if (input.rebased) scene.rebaseTilt(input.tx, input.ty);
            if (input.kickNormal > 0) {
                scene.kickNormal(input.kickNormal);
                kicks++;
            } else if (input.kickX != 0 || input.kickY != 0) {
                scene.kick(input.kickX, input.kickY);
                kicks++;
            }
        }
        if (phase > 10 && phase < 20 && frames % 43 == 0) {
            scene.grab(ids.get(random.nextInt(count)));
            scene.drag(width * random.nextFloat(), height * random.nextFloat(), dt);
            scene.release(random.nextFloat()*4800 - 2400, random.nextFloat()*4800 - 2400);
        }
        probe.step(dt, time, reference.tx, reference.ty, false);
        scene.step(dt, time, input.tx, input.ty, false);
        checkFeedback(ns / 1_000_000L);
        if (scene.isSleeping()) resting++;
        for (int i = 0; i < count; ++i) {
            Flow.Item p = scene.get(ids.get(i));
            float r = p.size * .5f;
            if (!(r > 0 && p.size <= size && Float.isFinite(p.a)
                    && p.x >= r && p.y >= r && p.x <= width - r && p.y <= height - r)) {
                throw new AssertionError("Off screen at " + frames + " for " + i + " of " + count);
            }
        }
        if (nextCheck == 2 * era && phase >= 13 || nextCheck == 2 * era + 1 && phase >= 28) {
            float y = probe.get(ids.get(0)).y;
            if ((nextCheck % 2 == 0 ? y > 45 : y < 723) || !probe.isSleeping()) {
                throw new AssertionError("Drift in rotation " + rotation + " at " + time + " s, y=" + y);
            }
            probes++;
            nextCheck++;
        }
        frames++;
    }

    private void checkFeedback(long now) {
        float speed = scene.consumeImpact();
        if (!Float.isFinite(speed) || speed < 0 || scene.consumeImpact() != 0) {
            throw new AssertionError("Invalid or repeated collision");
        }
        CollisionFeedback.Pulse pulse = normalFeedback.sample(speed, now, false);
        if (pulse != CollisionFeedback.Pulse.NONE) {
            if (speed < 105 || now - lastNormal < 145) throw new AssertionError("Unexpected pulse");
            if (pulse == CollisionFeedback.Pulse.SOFT) soft++;
            else firm++;
            lastNormal = now;
        }
        pulse = saverFeedback.sample(speed, now, true);
        if (pulse != CollisionFeedback.Pulse.NONE) {
            if (pulse != CollisionFeedback.Pulse.SOFT || speed < 220 || now - lastSaver < 820) {
                throw new AssertionError("Unexpected pulse in power saver");
            }
            lastSaver = now;
            saver++;
        }
    }

    // A long host suspension can skip a whole measurement window. The icon
    // must follow the new slope, so testing it against the old one is invalid.
    private void checkClock(long now, long previous) {
        if (nextCheck < now / (15 * SECOND)) {
            throw new AssertionError("Host missed orientation probe " + nextCheck +
                " after a clock gap of " + (now - previous) / 1_000_000L + " ms");
        }
    }

    private static void reading(Flow flow, TiltInput tilt, long ns, long delta, int rotation, float down) {
        orient(tilt, ns, rotation, down);
        if (tilt.rebased) flow.rebaseTilt(tilt.tx, tilt.ty);
        if (tilt.kickNormal != 0 || tilt.kickX != 0 || tilt.kickY != 0) {
            throw new AssertionError("Spurious shock after resuming");
        }
        flow.step(delta * 1e-9f, ns * 1e-9f, tilt.tx, tilt.ty, false);
    }

    private static void checkEdge(Flow flow, float down) {
        float y = flow.get("app").y;
        if (!flow.isSleeping() || (down < 0 ? !(y <= 45) : !(y >= 723))) {
            throw new AssertionError("Wrong edge after sleep, gravity=" + down + " y=" + y);
        }
    }

    private static long resume(int rotation, int rate, float before, float after, long gap) {
        Flow flow = new Flow();
        flow.resize(360, 768);
        flow.setGravity(true);
        flow.sync(java.util.List.of("app"));
        TiltInput tilt = new TiltInput();
        long ns = 2280 * SECOND, delta = SECOND / rate;
        for (int i = 0; i < 15 * rate; i++) reading(flow, tilt, ns += delta, delta, rotation, before);
        checkEdge(flow, before);
        reading(flow, tilt, ns += gap, gap, rotation, after);
        if (!tilt.rebased || flow.isSleeping() != (before == after)) {
            throw new AssertionError("Unexpected wake state after " + gap + " ns");
        }
        long resumed = ns;
        for (int i = 0; i < 13 * rate && !flow.isSleeping(); i++) {
            reading(flow, tilt, ns += delta, delta, rotation, after);
        }
        checkEdge(flow, after);
        return ns - resumed;
    }

    private static void checkResume() {
        long worst = 0;
        int cases = 0;
        for (int rotation = 0; rotation < 4; rotation++) {
            for (int angle = 0; angle <= 40; angle++) {
                float g = G * (.105f + .895f * angle / 40f);
                for (float before : new float[] {g, -g}) {
                    for (float after : new float[] {g, -g}) {
                        for (int rate : new int[] {15, 30, 60, 90, 120}) {
                            for (long gap : new long[] {10_953_900_000L, 23_953_900_000L, 60 * SECOND}) {
                                worst = Math.max(worst, resume(rotation, rate, before, after, gap));
                                cases++;
                            }
                        }
                    }
                }
            }
        }
        System.out.printf("OK resumes=%d longestSettleMs=%d%n", cases, worst / 1_000_000);
    }

    private void run(int seconds, boolean realtime) {
        if (seconds < 30 || seconds > 86400) throw new IllegalArgumentException("30..86400 seconds");
        long start = System.nanoTime(), ns = 0, previous = -16_666_667L;
        int report = 300;
        while (ns < seconds * SECOND) {
            if (realtime) checkClock(ns, previous);
            int rate = RATES[(int)(ns / (10 * SECOND) % RATES.length)];
            step(ns, (ns - previous) * 1e-9f, rate);
            previous = ns;
            if (ns >= report * SECOND) {
                System.out.printf("%ds frames=%d input=%d orientation=%d resting=%d%n",
                    report, frames, samples, probes, resting);
                report += 300;
            }
            long target = ns + SECOND / rate;
            if (realtime) {
                long wait;
                while ((wait = target - (System.nanoTime() - start)) > 0) {
                    LockSupport.parkNanos(wait);
                    if (Thread.interrupted()) throw new IllegalStateException("interrupted");
                }
                ns = System.nanoTime() - start;
            } else ns = target;
        }
        if (probes < 2 * (seconds / 30)) throw new AssertionError("Missed orientation probes");
        if (seconds >= 300 && (soft == 0 || firm == 0 || saver == 0 || saver >= soft + firm)) {
            throw new AssertionError("Insufficient collision coverage");
        }
        System.out.printf("Feedback events soft=%d firm=%d saver=%d%n", soft, firm, saver);
        System.out.printf("OK seconds=%d realtime=%b frames=%d samples=%d kicks=%d configurations=%d probes=%d resting=%d%n",
            seconds, realtime, frames, samples, kicks, changes, probes, resting);
    }

    public static void main(String[] args) {
        if (args.length == 1 && "--resume".equals(args[0])) checkResume();
        else new MobileEndurance().run(Integer.parseInt(args[0]), args.length == 2 && "--realtime".equals(args[1]));
    }
}
