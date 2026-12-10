/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.overlay

import io.github.cyberdi3go.penguinshell.system.AppSelfMetrics
import io.github.cyberdi3go.penguinshell.system.AppThreadInfo
import io.github.cyberdi3go.penguinshell.system.BatteryMetrics
import io.github.cyberdi3go.penguinshell.system.CpuCoreFreq
import io.github.cyberdi3go.penguinshell.system.CpuMetrics
import io.github.cyberdi3go.penguinshell.system.MemoryMetrics
import io.github.cyberdi3go.penguinshell.system.StorageMetrics
import io.github.cyberdi3go.penguinshell.system.SystemSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OverlaysFormatterTest {

    private fun sampleThreads() = listOf(
        AppThreadInfo(id = 1L, name = "main", state = "RUNNABLE", priority = 5, isDaemon = false),
        AppThreadInfo(id = 42L, name = "RenderThread", state = "RUNNABLE", priority = 7, isDaemon = false),
        AppThreadInfo(id = 19L, name = "DefaultDispatcher-worker-1", state = "TIMED_WAITING", priority = 5, isDaemon = true),
        AppThreadInfo(id = 88L, name = "Binder:4321_2", state = "WAITING", priority = 4, isDaemon = true),
    )

    private fun sampleSnapshot(
        cpuUsage: Float? = 42.5f,
        perCore: List<Float?> = listOf(52.0f, 34.0f, 18.5f, 61.2f, 12.0f, 8.5f, 24.0f, 40.0f),
        loadAvg: Triple<Float, Float, Float>? = Triple(1.42f, 1.18f, 0.96f),
        freqs: List<CpuCoreFreq> = listOf(
            CpuCoreFreq(0, 1804, 2803),
            CpuCoreFreq(1, 1400, 2803),
            CpuCoreFreq(2, 1200, 2400),
            CpuCoreFreq(3, 2100, 2803),
        ),
        batPct: Int? = 84,
        tempC: Float? = 31.4f,
        voltageMv: Int? = 4120,
        currentMa: Int? = -420,
        powerWatts: Float? = 1.73f,
        plugged: String? = "Battery",
    ) = SystemSnapshot(
        timestampMillis = 1_700_000_000_000L,
        memory = MemoryMetrics(
            totalBytes = 8L * 1024 * 1024 * 1024,
            usedBytes = 5L * 1024 * 1024 * 1024,
            freeBytes = 3L * 1024 * 1024 * 1024,
            lowMemory = false,
            buffersBytes = 128L * 1024 * 1024,
            cachedBytes = 1024L * 1024 * 1024,
            swapTotalBytes = 4L * 1024 * 1024 * 1024,
            swapUsedBytes = 512L * 1024 * 1024,
        ),
        cpu = CpuMetrics(
            cores = 8,
            usagePercent = cpuUsage,
            coreFreqs = freqs,
            perCoreUsage = perCore,
            loadAverage = loadAvg,
        ),
        battery = BatteryMetrics(
            percent = batPct,
            charging = false,
            status = "Discharging",
            tempC = tempC,
            voltageMv = voltageMv,
            currentMa = currentMa,
            powerWatts = powerWatts,
            plugged = plugged,
        ),
        storage = StorageMetrics(
            totalBytes = 112L * 1024 * 1024 * 1024,
            usedBytes = 64L * 1024 * 1024 * 1024,
            freeBytes = 48L * 1024 * 1024 * 1024,
        ),
        uptimeMillis = (2L * 24 * 60 + 5 * 60 + 12) * 60_000L,
        app = AppSelfMetrics(
            pid = 4321,
            heapUsedBytes = 24L * 1024 * 1024,
            heapMaxBytes = 256L * 1024 * 1024,
            activeThreads = 14,
            nativeHeapUsedBytes = 18L * 1024 * 1024,
            threads = sampleThreads(),
        ),
        deviceModel = "Pixel 9",
        socModel = "Tensor G4",
        androidRelease = "15",
        kernelVersion = "6.1.99",
    )

    // ── btop++ ───────────────────────────────────────────────────────────────

    @Test
    fun btopLinesNeverExceedRequestedColumns() {
        val snap = sampleSnapshot()
        for (cols in listOf(24, 30, 40, 56, 80)) {
            val text = BtopFormatter.render(
                snap = snap,
                cpuHistory = listOf(10f, 35f, 42.5f, 80f, 95f),
                ramHistory = listOf(60f, 61f, 62.5f),
                cols = cols,
                clockText = "23:45:01",
            ).text
            for (line in text.lines().filter { it.isNotEmpty() }) {
                assertTrue("Line length ${line.length} > $cols: '$line'", line.length <= cols)
            }
            assertTrue(text.contains("╭─"))
            assertTrue(text.contains("╰"))
        }
    }

    @Test
    fun btopBrailleGraphProducesRealUnicodeBrailleCells() {
        val rows = BtopFormatter.renderBrailleGraph(
            samples = listOf(0f, 25f, 50f, 75f, 100f, 100f),
            widthCells = 12,
            heightRows = 4,
        )
        assertEquals(4, rows.size)
        for (row in rows) {
            assertEquals(12, row.length)
            for (ch in row) {
                assertTrue("Char '${ch.code.toString(16)}' not in Braille block", ch in '\u2800'..'\u28FF')
            }
        }
        // Las dos últimas muestras son 100%, así que la última celda de todas las filas debe ser '⣿'.
        for (row in rows) {
            assertEquals('\u28FF', row.last())
        }
        // Las primeras columnas vacías deben ser '⠀'.
        assertEquals('\u2800', rows.first().first())
    }

    @Test
    fun btopHandlesNullCpuAndNullBatteryHonestlyWithoutInventingValues() {
        val snap = sampleSnapshot(
            cpuUsage = null,
            perCore = emptyList(),
            loadAvg = null,
            freqs = emptyList(),
            batPct = null,
            tempC = null,
            voltageMv = null,
            currentMa = null,
            powerWatts = null,
            plugged = null,
        )
        val (effective, label) = BtopFormatter.effectiveCpuPercent(snap.cpu)
        assertNull(effective)
        assertEquals("N/A", label)

        val text = BtopFormatter.render(
            snap = snap,
            cpuHistory = emptyList(),
            ramHistory = listOf(62.5f),
            cols = 48,
            clockText = "23:45:01",
        ).text
        assertTrue(text.contains("CPU N/A"))
        assertFalse(text.contains("°C"))
        assertFalse(text.contains("mV"))
        assertFalse(text.contains("mA"))
        assertTrue(text.contains("PID 4321"))
        assertTrue(text.contains("Android hides other apps"))
    }

    @Test
    fun btopFallsBackHonestlyToFreqPercentWhenStatBlocked() {
        val snap = sampleSnapshot(
            cpuUsage = null,
            perCore = emptyList(),
            freqs = listOf(CpuCoreFreq(0, 1400, 2800), CpuCoreFreq(1, 2800, 2800)),
        )
        val (pct, src) = BtopFormatter.effectiveCpuPercent(snap.cpu)
        assertNotNull(pct)
        assertEquals("freq%", src)
        assertEquals(75f, pct!!, 0.1f)
    }

    @Test
    fun btopHelpersFormatBoundsCleanly() {
        assertEquals("██████████", BtopFormatter.formatBar(150f, 10))
        assertEquals("░░░░░░░░░░", BtopFormatter.formatBar(-5f, 10))
        assertEquals("······▁█", BtopFormatter.formatSparkline(listOf(0f, 100f), 8))
        assertEquals("2d 05:12:00", BtopFormatter.formatUptime((2L * 24 * 60 + 5 * 60 + 12) * 60_000L))
        assertEquals("0B", BtopFormatter.formatBytes(0))
        assertEquals("512M", BtopFormatter.formatBytes(512L * 1024 * 1024))
        assertEquals(500L, BtopFormatter.nextInterval(1000L, -1))
        assertEquals(2000L, BtopFormatter.nextInterval(1000L, +1))
        assertEquals(500L, BtopFormatter.nextInterval(500L, -1))
    }

    // ── htop ─────────────────────────────────────────────────────────────────

    @Test
    fun htopHeaderNeverExceedsRequestedColumnsAndShowsClassicMeters() {
        val snap = sampleSnapshot()
        for (cols in listOf(28, 38, 52, 72, 90)) {
            val text = HtopFormatter.renderHeader(snap, cols).text
            for (line in text.lines().filter { it.isNotEmpty() }) {
                assertTrue("htop line ${line.length} > $cols: '$line'", line.length <= cols)
            }
            assertTrue(text.contains("Mem["))
            assertTrue(text.contains("Swp["))
            assertTrue(text.contains("Tasks:"))
            assertTrue(text.contains("Load average:"))
        }
    }

    @Test
    fun htopSortsAndFiltersThreadsAccurately() {
        val threads = sampleThreads()

        val byTidAsc = HtopFormatter.filterAndSort(threads, HtopSortColumn.TID, true, "")
        assertEquals(listOf(1L, 19L, 42L, 88L), byTidAsc.map { it.id })

        val byPriDesc = HtopFormatter.filterAndSort(threads, HtopSortColumn.PRI, false, "")
        assertEquals(42L, byPriDesc.first().id) // priority 7

        val byNameAsc = HtopFormatter.filterAndSort(threads, HtopSortColumn.NAME, true, "")
        assertEquals("Binder:4321_2", byNameAsc.first().name)

        val filtered = HtopFormatter.filterAndSort(threads, HtopSortColumn.TID, true, "render")
        assertEquals(1, filtered.size)
        assertEquals("RenderThread", filtered.first().name)

        val filteredByState = HtopFormatter.filterAndSort(threads, HtopSortColumn.TID, true, "RUNNABLE")
        assertEquals(2, filteredByState.size)
        val filteredByTid = HtopFormatter.filterAndSort(threads, HtopSortColumn.TID, true, "88")
        assertEquals(listOf(88L), filteredByTid.map { it.id })
    }

    // ── pipes ────────────────────────────────────────────────────────────────

    @Test
    fun pipesEngineAllTwelveTransitionsMatchStyleGlyphs() {
        for (style in PipeStyle.entries) {
            assertEquals(style.vertical, PipesEngine.glyphFor(PipesEngine.DIR_UP, PipesEngine.DIR_UP, style))
            assertEquals(style.vertical, PipesEngine.glyphFor(PipesEngine.DIR_DOWN, PipesEngine.DIR_DOWN, style))
            assertEquals(style.horizontal, PipesEngine.glyphFor(PipesEngine.DIR_LEFT, PipesEngine.DIR_LEFT, style))
            assertEquals(style.horizontal, PipesEngine.glyphFor(PipesEngine.DIR_RIGHT, PipesEngine.DIR_RIGHT, style))
            assertEquals(style.topRight, PipesEngine.glyphFor(PipesEngine.DIR_RIGHT, PipesEngine.DIR_DOWN, style))
            assertEquals(style.topRight, PipesEngine.glyphFor(PipesEngine.DIR_UP, PipesEngine.DIR_LEFT, style))
            assertEquals(style.bottomRight, PipesEngine.glyphFor(PipesEngine.DIR_RIGHT, PipesEngine.DIR_UP, style))
            assertEquals(style.bottomRight, PipesEngine.glyphFor(PipesEngine.DIR_DOWN, PipesEngine.DIR_LEFT, style))
            assertEquals(style.topLeft, PipesEngine.glyphFor(PipesEngine.DIR_LEFT, PipesEngine.DIR_DOWN, style))
            assertEquals(style.topLeft, PipesEngine.glyphFor(PipesEngine.DIR_UP, PipesEngine.DIR_RIGHT, style))
            assertEquals(style.bottomLeft, PipesEngine.glyphFor(PipesEngine.DIR_LEFT, PipesEngine.DIR_UP, style))
            assertEquals(style.bottomLeft, PipesEngine.glyphFor(PipesEngine.DIR_DOWN, PipesEngine.DIR_RIGHT, style))
        }
    }

    @Test
    fun pipesEngineStepsTranscodesAndClearsCleanly() {
        val eng = PipesEngine(cols = 24, rows = 16, pipeCount = 12, initialStyle = PipeStyle.HEAVY, rng = Random(7))
        assertEquals(8, eng.activePipeCount) // clamped to 1..8
        repeat(60) { eng.step() }
        assertTrue(eng.occupiedCount > 0)

        eng.cycleStyle()
        assertEquals(PipeStyle.DOUBLE, eng.style)
        val allowedDouble = setOf(' ', '║', '═', '╔', '╗', '╚', '╝')
        assertTrue(eng.grid.all { it.glyph in allowedDouble })

        eng.clear()
        assertEquals(0, eng.occupiedCount)
    }

    // ── cbonsai ──────────────────────────────────────────────────────────────

    @Test
    fun bonsaiEngineGrowsPotTrunkBranchesFoliageAndBlossoms() {
        val green = BonsaiEngine(cols = 36, rows = 24, blossom = false, rng = Random(123))
        assertTrue(green.totalSteps > 20)
        assertFalse(green.isFinished)
        // La maceta está presente desde el inicio
        assertTrue(green.grid.any { it.kind == BonsaiCellKind.POT })
        green.applyAll()
        assertTrue(green.isFinished)
        assertTrue(green.grid.any { it.kind == BonsaiCellKind.TRUNK })
        assertTrue(green.grid.any { it.kind == BonsaiCellKind.LEAF })
        assertFalse(green.grid.any { it.kind == BonsaiCellKind.BLOSSOM })

        val sakura = BonsaiEngine(cols = 36, rows = 24, blossom = true, rng = Random(123))
        sakura.applyAll()
        assertTrue(sakura.grid.any { it.kind == BonsaiCellKind.BLOSSOM })
    }

    // ── tty-clock ────────────────────────────────────────────────────────────

    @Test
    fun ttyClockDigitsAreUniformFiveRowsAndColorsCycleCompletely() {
        for (d in '0'..'9') {
            val rows = TtyClockFormatter.glyphRows(d)
            assertEquals(TtyClockFormatter.ROWS, rows.size)
            for (r in rows) assertEquals("Digit $d row width", TtyClockFormatter.DIGIT_WIDTH, r.length)
        }
        val renderedOn = TtyClockFormatter.renderTimeLines("12:34:56", colonVisible = true)
        val renderedOff = TtyClockFormatter.renderTimeLines("12:34:56", colonVisible = false)
        assertEquals(5, renderedOn.size)
        assertEquals(renderedOn.map { it.length }, renderedOff.map { it.length })
        assertTrue(renderedOn[1] != renderedOff[1]) // los dos puntos parpadean en la fila 1

        var c = TtyClockColor.fromName("green")
        val seen = mutableSetOf<TtyClockColor>()
        repeat(TtyClockColor.entries.size) {
            seen.add(c)
            c = c.next()
        }
        assertEquals(TtyClockColor.entries.size, seen.size)
        assertEquals(TtyClockColor.GREEN, c)
    }

    // ── cmatrix ──────────────────────────────────────────────────────────────

    @Test
    fun cmatrixEngineStepsAndWrapsWithinCharset() {
        val engine = CmatrixEngine(columns = 12, rows = 20, rng = Random(42))
        assertEquals(12, engine.drops.size)
        repeat(400) { engine.step(0.016f) }
        for (col in engine.drops) {
            assertEquals(20, col.chars.size)
            for (ch in col.chars) {
                assertTrue("Unexpected char '$ch'", ch in CmatrixEngine.CHARSET)
            }
            assertTrue(col.headY - col.trailLen <= 23f)
        }
    }
}
