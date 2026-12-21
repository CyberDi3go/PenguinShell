// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

/** Navigation for a single finger released after starting on the background. */
public enum BackgroundSwipe {
    OPEN_DRAWER, NOTIFICATIONS, QUICK_SEARCH, FILTER_DRAWER, BACK;

    static BackgroundSwipe resolve(float dx, float dy, float density, long durationMs, boolean inDrawer) {
        if (durationMs < 0 || durationMs > 650 || !(density > 0)) return null;
        float x = Math.abs(dx), y = Math.abs(dy);
        float threshold = 56 * density;
        // Require a dominant axis in either direction. A diagonal must not
        // open a different surface just because its last few pixels drift.
        if (y >= threshold && y > x * 1.6f) {
            if (inDrawer) return dy < 0 ? FILTER_DRAWER : BACK;
            return dy < 0 ? OPEN_DRAWER : NOTIFICATIONS;
        }
        if (!inDrawer && x >= threshold && x > y * 1.6f) return QUICK_SEARCH;
        return null;
    }
}
