// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

/** Limit motion to whole display periods. Scheduling between vsyncs avoids
 * alternating between a long and a short frame on 90/120 Hz displays. */
final class MobilePacing {
    int activeDelay, idleDelay, sensorMicros;

    void configure(float hz, boolean saving) {
        if (!Float.isFinite(hz) || hz < 20 || hz > 500) hz = 60;
        // Whole vsync periods avoid alternating frame lengths. Keep the
        // normal animation at or above 30 fps even on e.g. 144 Hz screens.
        activeDelay = delay(hz, (int) Math.ceil(hz / (saving ? 30 : 60) - .025f));
        int idle = saving ? (int) Math.ceil(hz / 15 - .025f) : (int) (hz / 30 + .025f);
        idleDelay = delay(hz, idle);
        // Brief knocks can fit between rendered frames. Sample the one
        // accelerometer independently while this surface is interactive.
        sensorMicros = saving ? 33_333 : 20_000;
    }

    private static int delay(float hz, int periods) {
        periods = Math.max(1, periods);
        return periods == 1 ? 0 : Math.round((periods - .5f) * 1000 / hz);
    }

    /** A vertical gesture must begin on empty space. Icons retain full two-axis throws. */
    static boolean swipe(float dx, float dy, float density, long durationMs) {
        return durationMs >= 0 && durationMs <= 650 && Math.abs(dy) >= 56 * density
                && Math.abs(dy) > Math.abs(dx) * 1.6f;
    }

    static float ease(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t*t*(3 - 2*t);
    }
}
