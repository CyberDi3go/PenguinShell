// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.overlay

import org.junit.Assert.*
import org.junit.Test

class MonitorDockTest {
    @Test fun staysOnChosenEdgeWithKeyboardAndRotation() {
        val dock = MonitorDock(false, .1f).drop(100f, 60f, 172, 80)
        assertTrue(dock.right)
        assertEquals(172, dock.x(172))
        assertEquals(60, dock.y(80))
        assertEquals(520, dock.x(520))
        assertEquals(240, dock.y(320))
        assertEquals(dock, dock.drop(-1f, 15f, 0, 0))
        assertEquals(0, dock.x(-5))
        assertEquals(0, dock.y(-25))
    }
    @Test fun nearestSideAndClampedPosition() {
        val dock = MonitorDock(true, 1f)
        assertEquals(MonitorDock(false, 0f), dock.drop(79f,-1000f,160,50))
        assertEquals(MonitorDock(true, 1f), dock.drop(80f,90f,160,50))
    }
    @Test fun initialAndMulticoreValues() {
        for (invalid in listOf(null, Float.NaN, -1000f, Float.POSITIVE_INFINITY)) assertEquals("—", meterNumber(invalid))
        assertEquals("314", meterNumber(314.2f))
        assertEquals("0,8", meterNumber(.77f))
        assertEquals("0", meterNumber(0f))
    }
}
