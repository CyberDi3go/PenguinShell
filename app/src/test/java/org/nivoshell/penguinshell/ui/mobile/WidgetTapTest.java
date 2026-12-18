// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import org.junit.Test;

import static org.junit.Assert.*;

public final class WidgetTapTest {
    @Test public void readingsAndAndroidProvidersHaveNoClickAction() {
        for (String id : new String[]{"clock", "ram", "cpu", "battery", "temperature",
                "provider/1", "provider/2", "unknown", "play/1"}) {
            assertFalse(id, FloatingHome.acceptsTap("@widget/" + id));
        }
    }

    @Test public void mediaControlsAndAppsKeepTheirClickAction() {
        for (String id : new String[]{"@widget/previous", "@widget/play", "@widget/next",
                "drawer", "terminal", "org.example.app", "org.example.app@123"}) {
            assertTrue(id, FloatingHome.acceptsTap(id));
        }
    }
}
