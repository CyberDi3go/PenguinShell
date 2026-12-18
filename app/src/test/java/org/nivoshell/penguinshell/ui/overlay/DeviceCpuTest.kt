// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.overlay

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.system.SystemMonitor
import org.nivoshell.penguinshell.system.SystemMonitor.ProcStatCpu

class DeviceCpuTest {
    @Test fun countsAllCoresAndDoesNotDoubleCountGuests() {
        val lines = listOf("cpu  10 5 5 70 10 0 0 0 6 2", "cpu  20 5 10 140 20 2 2 1 11 2")
        var index = 0
        val reader = DeviceCpu({ SystemMonitor.parseProcStatLine(lines[index++]) }, { error("unexpected fallback") })
        assertNull(reader.sample())
        assertFalse(reader.unavailable)
        assertEquals(20f, reader.sample()!!, .001f)
    }

    @Test fun androidDenialDoesNotCauseRepeatedRequests() {
        var attempts = 0
        val reader = DeviceCpu({ attempts++; null }, { attempts++; null })
        repeat(15) { assertNull(reader.sample()) }
        assertTrue(reader.unavailable)
        assertEquals(2, attempts)
    }

    @Test fun switchingSourcesRebasesTheCounter() {
        var available = true
        var total = 1000L
        val reader = DeviceCpu({ if (available) ProcStatCpu(100, 40) else null }, { ProcStatCpu(total, 300) })
        assertNull(reader.sample())
        available = false
        assertNull(reader.sample())
        total += 10
        assertEquals(100f, reader.sample()!!, 0f)
        reader.rebase()
        assertNull(reader.sample())
        total = 700
        assertNull(reader.sample())
    }

    @Test fun invalidIdleAndMalformedTicksAreNeverDisplayedAsZero() {
        var counters = ProcStatCpu(100L, 70L)
        val reader = DeviceCpu({ counters }, { null })
        assertNull(reader.sample())
        counters = ProcStatCpu(101L, 72L)
        assertNull(reader.sample())
        counters = ProcStatCpu(150L, 71L)
        assertNull(reader.sample())
        for (row in listOf("cpu 4 a 5 6 7", "cpu 1 2 -1 4", "cpu 9223372036854775807 1 2 3",
            "cpu 0 0 0 9223372036854775808")) assertNull(SystemMonitor.parseProcStatLine(row))
    }
}
