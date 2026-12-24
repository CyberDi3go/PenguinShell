// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

/**
 * What a single finger did on the empty background. Home reports the gesture
 * and leaves its meaning to the settings. In the drawer, up and
 * down have a fixed meaning and the sides turn its pages.
 */
public enum BackgroundSwipe {
    UP, DOWN, LEFT, RIGHT, DOUBLE_TAP, HOLD, FILTER_DRAWER, BACK;

    static BackgroundSwipe resolve(float dx, float dy, float density, long durationMs, boolean inDrawer) {
        if (durationMs < 0 || durationMs > 650 || !(density > 0)) return null;
        float x = Math.abs(dx), y = Math.abs(dy);
        float threshold = 56 * density;
        // Require a dominant axis in either direction. A diagonal must not
        // open a different surface just because its last few pixels drift.
        if (y >= threshold && y > x * 1.6f) {
            if (inDrawer) return dy < 0 ? FILTER_DRAWER : BACK;
            return dy < 0 ? UP : DOWN;
        }
        if (x >= threshold && x > y * 1.6f) return dx < 0 ? LEFT : RIGHT;
        return null;
    }

    /** Two short taps, close in both time and space. The interval runs from release to release. */
    static boolean pairs(long intervalMs, float dx, float dy, float density) {
        float reach = 48 * density;
        return intervalMs > 40 && intervalMs <= 340 && dx*dx + dy*dy <= reach*reach;
    }
}
