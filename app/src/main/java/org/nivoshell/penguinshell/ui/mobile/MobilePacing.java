// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

/** Limit motion to whole display periods. Scheduling between vsyncs avoids
 * alternating between a long and a short frame on 90/120 Hz displays. */
final class MobilePacing {
    int activeDelay, idleDelay, sensorMicros;
    // Watch real frame times. A phone that is hot or busy goes back to 60 fps for
    // a while, because an even 60 looks smoother than an uneven 120.
    private static final int WINDOW = 90;
    private static final long REST_MS = 20_000;
    private float period = 1000f / 60;
    private boolean boosted;
    private int frames, late;
    private long restUntil;

    /** Smooth uses up to 120 fps during gestures and fast motion on screens that offer it. */
    void configure(float hz, boolean saving, boolean smooth, long now) {
        if (!Float.isFinite(hz) || hz < 20 || hz > 500) hz = 60;
        boosted = smooth && !saving && hz > 65 && now >= restUntil;
        // Whole vsync periods avoid alternating frame lengths. Keep the
        // normal animation at or above 30 fps even on e.g. 144 Hz screens.
        activeDelay = delay(hz, (int) Math.ceil(hz / (saving ? 30 : boosted ? 120 : 60) - .025f));
        period = 1000f / hz * Math.max(1, (float) Math.ceil(hz / 120 - .025f));
        int idle = saving ? (int) Math.ceil(hz / 15 - .025f) : (int) (hz / 30 + .025f);
        idleDelay = delay(hz, idle);
        // Brief knocks can fit between rendered frames. Sample the one
        // accelerometer independently while this surface is interactive.
        sensorMicros = saving ? 33_333 : 20_000;
    }

    /** Feed the interval between two consecutive active frames. True once the pace must drop. */
    boolean strained(float intervalMs, long now) {
        if (!boosted) { frames = late = 0; return false; }
        if (intervalMs > 1.65f * period) late++;
        if (++frames < WINDOW) return false;
        boolean slow = late * 3 > frames;
        frames = late = 0;
        if (!slow) return false;
        restUntil = now + REST_MS;
        return true;
    }

    private static int delay(float hz, int periods) {
        periods = Math.max(1, periods);
        return periods == 1 ? 0 : Math.round((periods - .5f) * 1000 / hz);
    }

    static float ease(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t*t*(3 - 2*t);
    }

    /** From 1 to 0 like a soft spring. It passes the end by a seventh, once, and rests at t = 1. */
    static float rebound(float t) {
        if (t <= 0) return 1;
        if (t >= 1) return 0;
        return (float) (Math.exp(-5.2 * t) * Math.cos(7.4 * t)) * (1 - t * t * t);
    }
}
