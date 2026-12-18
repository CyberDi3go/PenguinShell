// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.overlay

import org.junit.Assert.*
import org.junit.Test

class PerformanceReaderTest {
    @Test fun oneCoreIsOneHundredAndMulticoreIsNotClipped() {
        val reader = PerformanceReader()
        assertNull(reader.cpuDelta(0, 0))
        assertEquals(100f, reader.cpuDelta(750, 750)!!, 0f)
        assertEquals(225f, reader.cpuDelta(1750, 3000)!!, 0f)
        assertEquals(0f, reader.cpuDelta(1875, 3000)!!, 0f)
        assertEquals(12.5f, reader.cpuDelta(2675, 3100)!!, 0f)
    }

    @Test fun pauseAndInvalidCountersDoNotReportFabricatedUsage() {
        val reader = PerformanceReader()
        assertNull(reader.cpuDelta(100, 25))
        assertNull(reader.cpuDelta(100, 25))
        assertNull(reader.cpuDelta(50, 25))
        assertNull(reader.cpuDelta(100, 20))
        assertNull(reader.cpuDelta(110, -1))
        assertNull(reader.cpuDelta(120, 55))
        assertNull(reader.cpuDelta(-1, 60))
        assertNull(reader.cpuDelta(150, 70))
        assertEquals(50f, reader.cpuDelta(250, 120)!!, 0f)
        reader.reset()
        assertNull(reader.cpuDelta(90_000, 900))
        assertEquals(25f, reader.cpuDelta(91_000, 1150)!!, 0f)
    }

    @Test fun longUptimePreservesSmallDeltas() {
        val reader = PerformanceReader()
        assertNull(reader.cpuDelta(Long.MAX_VALUE - 1000, Long.MAX_VALUE - 5))
        assertEquals(.5f, reader.cpuDelta(Long.MAX_VALUE, Long.MAX_VALUE)!!, 0f)
    }

    @Test fun statmReportsResidentPagesUsingTheActualPageSize() {
        val row = " 14012\t  1024 256 16 0 128 0\n"
        for (page in listOf(4096L, 16384L, 65536L)) {
            assertEquals(1024L * page, PerformanceReader.statmBytes(row, page))
        }
        for (bad in listOf(-1L, 0L, 1L, 4095L, 9756L)) {
            assertNull(PerformanceReader.statmBytes(row, bad))
        }
        for (bad in listOf("", " ", "12", "12 13", "12 +2", "12 -1", "12 0", "12 3.2",
            "x 2", "12 3k", "9223372036854775807 9223372036854775807")) {
            assertNull(bad, PerformanceReader.statmBytes(bad, 4096L))
        }
    }

    @Test fun statusUsesOnlyResidentKilobytesAndRejectsOverflow() {
        assertEquals(13312L, PerformanceReader.statusBytes("VmRSS:\t     13 kB"))
        assertEquals(123L * 1024L, PerformanceReader.statusBytes("VmRSS: 123  kB\n"))
        for (bad in listOf("", "VmHWM: 45 kB", "VmSize: 123 kB", "RssAnon: 123 kB",
            "VmRSS: 1 MB", "VmRSS: kB", "VmRSS: -4 kB", "VmRSS: 0 kB", "VmRSS: 4 kB kB",
            "VmRSS: 9223372036854775807 kB", "VmRSS: 9223372036854775808 kB")) {
            assertNull(bad, PerformanceReader.statusBytes(bad))
        }
    }
}
