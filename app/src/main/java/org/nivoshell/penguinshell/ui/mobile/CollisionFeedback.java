// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

/**
 * Decides which contacts are felt and how strongly. One pulse at a time, never a queue.
 * A sustained rattle widens the interval between pulses, but it is never muted: whoever
 * keeps shaking the phone keeps feeling the icons.
 */
final class CollisionFeedback {
    private static final int GAP_MS = 64, ANSWER_MS = 120, SHAKE_MS = 420;
    private static final long NEVER = Long.MIN_VALUE / 4;
    private long last = NEVER, shakenAt = NEVER, answerAt = NEVER;
    // How busy the last second has been, from 0 to 1.
    private float previous, load;

    void reset() {
        last = shakenAt = answerAt = NEVER;
        previous = load = 0;
    }

    /** The phone itself has pushed the icons. A moving hand masks a light pulse, so the
     * next ones are firmer, and a push that hits nothing still gets one answer. */
    void shaken(long now) {
        shakenAt = now;
        if (answerAt == NEVER) answerAt = now + ANSWER_MS;
    }

    /** Strength of the pulse to play for this frame, from 0 (none) to 1. Speed is in dp/s. */
    float sample(float speed, long now, boolean saving) {
        float floor = saving ? 220 : 105, strength = 0;
        if (Float.isFinite(speed) && speed >= floor)
            strength = .26f + .74f * (float) Math.sqrt(Math.min(1, (speed - floor) / 1100));
        boolean shaking = now - shakenAt < SHAKE_MS;
        if (strength > 0 && shaking) strength = .5f + .5f * strength;
        if (strength == 0 && answerAt != NEVER && now >= answerAt) {
            // A late frame is no longer an answer.
            if (now < answerAt + 200) strength = .55f;
            else answerAt = NEVER;
        }
        if (strength == 0) return 0;
        long since = now - last;
        if (since < (saving ? 170 : GAP_MS)) return 0;
        // Shortly after a pulse only a clearly harder blow gets through.
        if (since < (saving ? 380 : 95 + 120 * load) && strength < 1.2f * previous) return 0;
        load = Math.min(1, load * (float) Math.exp(-Math.min(since, 9000) / 900f) + .16f);
        last = now;
        previous = strength;
        answerAt = NEVER;
        return shaking ? strength : strength * (1 - .3f * load);
    }
}
