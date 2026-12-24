// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

/** One transient click for a physical contact, never a queue of vibrations. */
final class CollisionFeedback {
    enum Pulse { NONE, SOFT, FIRM }
    private long next, burstEnd;
    private int pulses;
    // A pile that keeps rattling goes quiet after a few pulses, until it rests for a moment.
    private static final int TIRED = 6, REST_MS = 1400;
    private long last;
    private int streak;

    void reset() {
        next = burstEnd = last = 0;
        pulses = streak = 0;
    }

    /** A new gesture may be felt again, however long the pile has been rattling. */
    void refresh() { streak = 0; }

    Pulse sample(float speed, long now, boolean saving) {
        if (!Float.isFinite(speed) || speed < (saving ? 220 : 105) || now < next) return Pulse.NONE;
        if (now - last > REST_MS) streak = 0;
        last = now;
        if (streak >= TIRED) return Pulse.NONE;
        if (now >= burstEnd) {
            burstEnd = now + (saving ? 820 : 660);
            pulses = 0;
        }
        // A stack can produce scores of simultaneous contacts. Leave a quiet
        // interval after the first two, even during a sustained shake.
        if (pulses >= (saving ? 1 : 2)) return Pulse.NONE;
        next = now + 145;
        pulses++;
        streak++;
        return !saving && speed >= 820 ? Pulse.FIRM : Pulse.SOFT;
    }
}
