/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.system

import android.os.BatteryManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SystemMonitorTest {

    @Test fun parseProcMeminfoExtraeCamposRealesEnBytes() {
        val sample = """
            MemTotal:       12288000 kB
            MemFree:         1024000 kB
            MemAvailable:    4096000 kB
            Buffers:          128000 kB
            Cached:          2048000 kB
            SwapTotal:       4096000 kB
            SwapFree:        3072000 kB
            LineaRaraSinDosPuntos
            Otro: no_es_numero
        """.trimIndent()
        val info = SystemMonitor.parseProcMeminfo(sample)
        assertEquals(12288000L * 1024L, info.memTotalBytes)
        assertEquals(4096000L * 1024L, info.memAvailableBytes)
        assertEquals(1024000L * 1024L, info.memFreeBytes)
        assertEquals(128000L * 1024L, info.buffersBytes)
        assertEquals(2048000L * 1024L, info.cachedBytes)
        assertEquals(4096000L * 1024L, info.swapTotalBytes)
        assertEquals(3072000L * 1024L, info.swapFreeBytes)
    }

    @Test fun parseProcStatYDeltaCpuGlobalYPorNucleo() {
        val s1 = SystemMonitor.parseProcStat(
            """
            cpu  100 20 80 800 50 10 5 0 0 0
            cpu0 50 10 40 400 0 0 0 0
            cpu1 50 10 40 400 0 0 0 0
            intr 12345
            """.trimIndent(),
        )
        val s2 = SystemMonitor.parseProcStat(
            """
            cpu  150 20 110 820 50 10 5 0 0 0
            cpu0 100 10 40 450 0 0 0 0
            cpu1 50 10 50 490 0 0 0 0
            """.trimIndent(),
        )
        assertNotNull(s1.aggregate)
        assertNotNull(s2.aggregate)
        assertEquals(80f, SystemMonitor.computeCpuUsagePercent(s1.aggregate!!, s2.aggregate!!)!!, 0.01f)
        assertEquals(50f, SystemMonitor.computeCpuUsagePercent(s1.perCore[0]!!, s2.perCore[0]!!)!!, 0.01f)
        assertEquals(10f, SystemMonitor.computeCpuUsagePercent(s1.perCore[1]!!, s2.perCore[1]!!)!!, 0.01f)
    }

    @Test fun parseProcStatRechazaLineasInvalidasODeltaCero() {
        assertNull(SystemMonitor.parseProcStatLine("cpu0 10 20 30 40"))
        assertNull(SystemMonitor.parseProcStatLine("cpu  10 20"))
        assertNull(SystemMonitor.parseProcStatLine(""))
        val same = SystemMonitor.ProcStatCpu(total = 1000L, idle = 500L)
        assertNull(SystemMonitor.computeCpuUsagePercent(same, same))
    }

    @Test fun parseProcLoadAvgValidoEInvalido() {
        val avg = SystemMonitor.parseProcLoadAvg("1.24 0.85 0.42 2/812 19421\n")
        assertNotNull(avg)
        assertEquals(1.24f, avg!!.first, 0.001f)
        assertEquals(0.85f, avg.second, 0.001f)
        assertEquals(0.42f, avg.third, 0.001f)
        assertNull(SystemMonitor.parseProcLoadAvg("1.24 0.85"))
        assertNull(SystemMonitor.parseProcLoadAvg("bad data here"))
        assertNull(SystemMonitor.parseProcLoadAvg("-1.0 0.5 0.2"))
    }

    @Test fun parseKhzToMhzConvierteYFiltraBasura() {
        assertEquals(2400, SystemMonitor.parseKhzToMhz("2400000\n"))
        assertEquals(1804, SystemMonitor.parseKhzToMhz(" 1804800 "))
        assertNull(SystemMonitor.parseKhzToMhz("0"))
        assertNull(SystemMonitor.parseKhzToMhz("-100"))
        assertNull(SystemMonitor.parseKhzToMhz("n/a"))
    }

    @Test fun mapBatteryStatusVoltajeCorrientePotenciaYFuente() {
        assertEquals("Charging" to true, SystemMonitor.mapBatteryStatus(BatteryManager.BATTERY_STATUS_CHARGING))
        assertEquals("Full" to true, SystemMonitor.mapBatteryStatus(BatteryManager.BATTERY_STATUS_FULL))
        assertEquals("Discharging" to false, SystemMonitor.mapBatteryStatus(BatteryManager.BATTERY_STATUS_DISCHARGING))
        assertEquals("Not charging" to false, SystemMonitor.mapBatteryStatus(BatteryManager.BATTERY_STATUS_NOT_CHARGING))
        assertEquals("Unknown" to false, SystemMonitor.mapBatteryStatus(BatteryManager.BATTERY_STATUS_UNKNOWN))

        assertEquals(4180, SystemMonitor.normalizeVoltageMv(4180))
        assertEquals(4180, SystemMonitor.normalizeVoltageMv(4_180_000))
        assertNull(SystemMonitor.normalizeVoltageMv(0))
        assertNull(SystemMonitor.normalizeVoltageMv(-1))

        assertEquals(-450, SystemMonitor.normalizeCurrentMa(-450_000))
        assertEquals(2500, SystemMonitor.normalizeCurrentMa(2_500_000))
        assertEquals(-320, SystemMonitor.normalizeCurrentMa(-320))
        assertNull(SystemMonitor.normalizeCurrentMa(0))
        assertNull(SystemMonitor.normalizeCurrentMa(Int.MIN_VALUE))

        assertEquals(4.0f, SystemMonitor.computePowerWatts(4000, -1000)!!, 0.001f)
        assertNull(SystemMonitor.computePowerWatts(null, -1000))
        assertNull(SystemMonitor.computePowerWatts(4000, null))

        assertEquals("AC", SystemMonitor.mapBatteryPlugged(BatteryManager.BATTERY_PLUGGED_AC))
        assertEquals("USB", SystemMonitor.mapBatteryPlugged(BatteryManager.BATTERY_PLUGGED_USB))
        assertEquals("Wireless", SystemMonitor.mapBatteryPlugged(BatteryManager.BATTERY_PLUGGED_WIRELESS))
        assertEquals("Battery", SystemMonitor.mapBatteryPlugged(0))
        assertNull(SystemMonitor.mapBatteryPlugged(-1))
    }

    @Test fun readLiveThreadsDevuelveHilosRealesDelProceso() {
        val threads = SystemMonitor.readLiveThreads()
        assertTrue("Debe incluir al menos el hilo actual", threads.isNotEmpty())
        val currentName = Thread.currentThread().name
        assertTrue(threads.any { it.name == currentName })
    }

    @Test fun systemMonitorSinRedNiEscrituraADisco() {
        val candidates = listOf(
            File("src/main/java/io/github/cyberdi3go/penguinshell/system/SystemMonitor.kt"),
            File("app/src/main/java/io/github/cyberdi3go/penguinshell/system/SystemMonitor.kt"),
        )
        val src = candidates.firstOrNull { it.exists() }?.readText()
        assertNotNull("No se encontró SystemMonitor.kt", src)
        for (forbidden in listOf("java.net.", "HttpURLConnection", "Socket", "okhttp", "FileOutputStream", "writeText", "SharedPreferences")) {
            assertFalse("SystemMonitor.kt no debe usar $forbidden", src!!.contains(forbidden))
        }
        assertTrue(src!!.contains("fun snapshot(context: Context): SystemSnapshot"))
    }
}
