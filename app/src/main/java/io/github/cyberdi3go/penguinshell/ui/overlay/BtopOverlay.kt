/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cyberdi3go.penguinshell.R
import io.github.cyberdi3go.penguinshell.system.AppThreadInfo
import io.github.cyberdi3go.penguinshell.system.CpuMetrics
import io.github.cyberdi3go.penguinshell.system.SystemMonitor
import io.github.cyberdi3go.penguinshell.system.SystemSnapshot
import io.github.cyberdi3go.penguinshell.ui.components.TermFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Formateo puro del monitor moderno `btop++` (marcos Unicode redondeados `╭─ ... ─╮`,
 * gráficos Braille multi-fila reales `⠀..⣿`, rejilla de núcleos en 2 columnas, desglose
 * de memoria/swap/heap, almacenamiento y telemetría de batería, e hilos reales del proceso).
 * 100 % sin dependencias Android para tests JVM. Nunca inventa métricas cuando son `null`.
 */
object BtopFormatter {

    private const val SPARK = "▁▂▃▄▅▆▇█"
    private val BRAILLE_LEFT = intArrayOf(0x01, 0x02, 0x04, 0x40)
    private val BRAILLE_RIGHT = intArrayOf(0x08, 0x10, 0x20, 0x80)

    const val HISTORY_CAPACITY = 60
    val REFRESH_INTERVALS_MS = longArrayOf(500L, 1000L, 2000L)

    // Paleta moderna btop++ sobre negro OLED
    val COLOR_BG = Color(0xFF000000)
    val COLOR_TEXT = Color(0xFFE0E4EA)
    val COLOR_DIM = Color(0xFF7B8494)
    val COLOR_BORDER_CPU = Color(0xFF3DDC84)
    val COLOR_BORDER_MEM = Color(0xFFBD93F9)
    val COLOR_BORDER_DISK = Color(0xFF26C6DA)
    val COLOR_BORDER_PROC = Color(0xFF64B5F6)
    val COLOR_CYAN = Color(0xFF4DD0E1)
    val COLOR_GREEN = Color(0xFF3DDC84)
    val COLOR_AMBER = Color(0xFFFFB74D)
    val COLOR_RED = Color(0xFFFF5555)
    val COLOR_PINK = Color(0xFFFF6B9D)
    val COLOR_VIOLET = Color(0xFF9C7CF4)

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "N/A"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.1fG", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.0fM", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0fK", bytes / kb)
            else -> "${bytes}B"
        }
    }

    fun formatMhz(mhz: Int): String = when {
        mhz >= 1000 -> String.format(Locale.US, "%.2fG", mhz / 1000.0)
        else -> "${mhz}M"
    }

    fun formatUptime(millis: Long): String {
        val totalSec = (millis / 1000L).coerceAtLeast(0L)
        val days = totalSec / 86_400L
        val hours = (totalSec % 86_400L) / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (days > 0) {
            String.format(Locale.US, "%dd %02d:%02d:%02d", days, hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
        }
    }

    fun formatBar(percent: Float?, width: Int): String {
        val w = width.coerceAtLeast(2)
        if (percent == null) return "░".repeat(w)
        val clamped = percent.coerceIn(0f, 100f)
        val filled = ((clamped / 100f) * w).roundToInt().coerceIn(0, w)
        return "█".repeat(filled) + "░".repeat(w - filled)
    }

    fun formatSparkline(samples: List<Float>, width: Int): String {
        val w = width.coerceAtLeast(1)
        if (samples.isEmpty()) return "·".repeat(w)
        val tail = if (samples.size > w) samples.subList(samples.size - w, samples.size) else samples
        val pad = w - tail.size
        val sb = StringBuilder(w)
        repeat(pad) { sb.append('·') }
        for (v in tail) {
            val idx = ((v.coerceIn(0f, 100f) / 100f) * (SPARK.length - 1)).roundToInt()
                .coerceIn(0, SPARK.length - 1)
            sb.append(SPARK[idx])
        }
        return sb.toString()
    }

    /**
     * Renderiza un gráfico Braille real multi-fila (`U+2800`..`U+28FF`), 2×4 puntos por celda.
     * Cada columna de caracteres aloja 2 muestras consecutivas (2× resolución horizontal).
     * Las muestras más recientes aparecen alineadas a la derecha.
     */
    fun renderBrailleGraph(samples: List<Float>, widthCells: Int, heightRows: Int): List<String> {
        val w = widthCells.coerceAtLeast(1)
        val h = heightRows.coerceAtLeast(1)
        val totalSlots = w * 2
        val totalLevels = h * 4
        val values = FloatArray(totalSlots)
        val count = minOf(samples.size, totalSlots)
        val srcStart = samples.size - count
        val dstStart = totalSlots - count
        for (i in 0 until count) {
            values[dstStart + i] = samples[srcStart + i].coerceIn(0f, 100f)
        }

        val filledLevels = IntArray(totalSlots) { i ->
            val v = values[i]
            if (v <= 0f) 0
            else ((v / 100f) * totalLevels).roundToInt().coerceIn(1, totalLevels)
        }

        return List(h) { row ->
            val rowBaseHeight = (h - 1 - row) * 4
            val sb = StringBuilder(w)
            for (col in 0 until w) {
                val leftFill = filledLevels[col * 2]
                val rightFill = filledLevels[col * 2 + 1]
                var mask = 0
                for (subRow in 0..3) {
                    val threshold = rowBaseHeight + (4 - subRow)
                    if (leftFill >= threshold) mask = mask or BRAILLE_LEFT[subRow]
                    if (rightFill >= threshold) mask = mask or BRAILLE_RIGHT[subRow]
                }
                sb.append((0x2800 + mask).toChar())
            }
            sb.toString()
        }
    }

    /**
     * Métrica de CPU honesta para el gráfico:
     * - Si `/proc/stat` devolvió porcentaje real, se usa ese valor etiquetado `"cpu"`.
     * - Si `/proc/stat` está bloqueado por SELinux pero existen frecuencias actuales y máximas
     *   en `/sys/devices/system/cpu`, se calcula el % medio de frecuencia etiquetado `"freq%"`.
     * - Si tampoco hay frecuencias válidas, devuelve `null` etiquetado `"N/A"`.
     */
    fun effectiveCpuPercent(cpu: CpuMetrics): Pair<Float?, String> {
        if (cpu.usagePercent != null) return cpu.usagePercent.coerceIn(0f, 100f) to "cpu"
        val ratios = cpu.coreFreqs.mapNotNull { cf ->
            val cur = cf.curMhz
            val max = cf.maxMhz
            if (cur != null && max != null && max > 0) (cur.toFloat() / max.toFloat()) * 100f else null
        }
        if (ratios.isNotEmpty()) {
            return ratios.average().toFloat().coerceIn(0f, 100f) to "freq%"
        }
        return null to "N/A"
    }

    fun thermalColor(percent: Float?): Color = when {
        percent == null -> COLOR_DIM
        percent >= 85f -> COLOR_RED
        percent >= 65f -> COLOR_AMBER
        percent >= 35f -> COLOR_CYAN
        else -> COLOR_GREEN
    }

    fun batteryColor(percent: Int?, charging: Boolean): Color = when {
        percent == null -> COLOR_DIM
        percent <= 15 && !charging -> COLOR_RED
        percent <= 35 && !charging -> COLOR_AMBER
        charging -> COLOR_CYAN
        else -> COLOR_GREEN
    }

    fun nextInterval(currentMs: Long, step: Int): Long {
        val idx = REFRESH_INTERVALS_MS.indexOf(currentMs).let { if (it < 0) 1 else it }
        val next = (idx + step).coerceIn(0, REFRESH_INTERVALS_MS.lastIndex)
        return REFRESH_INTERVALS_MS[next]
    }

    fun render(
        snap: SystemSnapshot,
        cpuHistory: List<Float>,
        ramHistory: List<Float>,
        cols: Int,
        clockText: String,
        paused: Boolean = false,
        intervalMs: Long = 1000L,
    ): AnnotatedString {
        val w = cols.coerceIn(24, 120)
        val inner = (w - 2).coerceAtLeast(20)
        val (cpuMetric, cpuSource) = effectiveCpuPercent(snap.cpu)
        val cpuBorder = thermalColor(cpuMetric).let { if (it == COLOR_DIM) COLOR_BORDER_CPU else it }

        return buildAnnotatedString {
            // ── 1. PANEL CPU ───────────────────────────────────────────────────────
            val cpuRight = when {
                cpuMetric != null && cpuSource == "cpu" ->
                    String.format(Locale.US, "%.1f%% · %dc", cpuMetric, snap.cpu.cores)
                cpuMetric != null ->
                    String.format(Locale.US, "freq %.0f%% · %dc", cpuMetric, snap.cpu.cores)
                else -> "stat N/A · ${snap.cpu.cores}c"
            }
            appendRoundedTop("cpu", cpuRight, w, cpuBorder)

            // Gráfico Braille multi-fila (4 filas = 16 niveles verticales)
            val brailleRows = if (w >= 34) 4 else 3
            val cpuGraph = renderBrailleGraph(cpuHistory, inner, brailleRows)
            cpuGraph.forEachIndexed { rowIdx, line ->
                val rowColor = brailleThermalRowColor(rowIdx, brailleRows)
                appendBoxLine(w, cpuBorder) {
                    withStyle(SpanStyle(color = rowColor)) { append(line) }
                }
            }

            // Línea de resumen CPU + Load average + SoC
            val loadStr = snap.cpu.loadAverage?.let { (l1, l5, l15) ->
                String.format(Locale.US, "load %.2f %.2f %.2f", l1, l5, l15)
            } ?: "load N/A"
            val statLabel = when {
                snap.cpu.usagePercent != null -> String.format(Locale.US, "CPU %4.1f%%", snap.cpu.usagePercent)
                cpuMetric != null -> String.format(Locale.US, "Freq %3.0f%% (stat N/A)", cpuMetric)
                else -> "CPU N/A (SELinux)"
            }
            appendBoxLine(w, cpuBorder) {
                val leftPart = fitText(statLabel, (inner * 0.52f).roundToInt().coerceAtLeast(10))
                val rightSpace = (inner - leftPart.length - 1).coerceAtLeast(0)
                withStyle(SpanStyle(color = thermalColor(cpuMetric), fontWeight = FontWeight.Bold)) {
                    append(leftPart)
                }
                if (rightSpace > 0) {
                    val rightFit = fitText(loadStr, rightSpace)
                    val gap = (inner - leftPart.length - rightFit.length).coerceAtLeast(1)
                    append(" ".repeat(gap))
                    withStyle(SpanStyle(color = COLOR_DIM)) { append(rightFit) }
                }
            }

            // Rejilla 2 columnas de TODOS los núcleos (C0..C7...)
            val coreCount = snap.cpu.cores.coerceAtLeast(snap.cpu.coreFreqs.size).coerceAtLeast(1)
            val freqByCore = snap.cpu.coreFreqs.associateBy { it.core }
            val twoCols = inner >= 32 && coreCount >= 2
            if (twoCols) {
                val colW = (inner - 2) / 2
                val rowsNeeded = (coreCount + 1) / 2
                for (r in 0 until rowsNeeded) {
                    val leftIdx = r * 2
                    val rightIdx = r * 2 + 1
                    appendBoxLine(w, cpuBorder) {
                        appendCoreCell(snap.cpu, freqByCore, leftIdx, colW)
                        if (rightIdx < coreCount) {
                            append("  ")
                            appendCoreCell(snap.cpu, freqByCore, rightIdx, inner - colW - 2)
                        } else {
                            append(" ".repeat((inner - colW).coerceAtLeast(0)))
                        }
                    }
                }
            } else {
                for (i in 0 until coreCount) {
                    appendBoxLine(w, cpuBorder) {
                        appendCoreCell(snap.cpu, freqByCore, i, inner)
                    }
                }
            }
            appendRoundedBottom(w, cpuBorder)
            append('\n')

            // ── 2. PANEL MEM ───────────────────────────────────────────────────────
            val memRight = String.format(
                Locale.US,
                "%s/%s (%.0f%%)",
                formatBytes(snap.memory.usedBytes),
                formatBytes(snap.memory.totalBytes),
                snap.memory.usedPercent,
            )
            appendRoundedTop("mem", memRight, w, COLOR_BORDER_MEM)

            val availPct = if (snap.memory.totalBytes > 0L) {
                (snap.memory.freeBytes.toFloat() / snap.memory.totalBytes.toFloat()) * 100f
            } else 0f
            val cachedPct = snap.memory.cachedBytes?.let { c ->
                if (snap.memory.totalBytes > 0L) (c.toFloat() / snap.memory.totalBytes.toFloat()) * 100f else null
            }
            val buffPct = snap.memory.buffersBytes?.let { b ->
                if (snap.memory.totalBytes > 0L) (b.toFloat() / snap.memory.totalBytes.toFloat()) * 100f else null
            }
            val swapPct = if (snap.memory.swapTotalBytes != null && snap.memory.swapTotalBytes > 0L && snap.memory.swapUsedBytes != null) {
                (snap.memory.swapUsedBytes.toFloat() / snap.memory.swapTotalBytes.toFloat()) * 100f
            } else null

            appendMetricBarLine(
                w = w,
                inner = inner,
                borderColor = COLOR_BORDER_MEM,
                label = "Used",
                valueText = formatBytes(snap.memory.usedBytes),
                percent = snap.memory.usedPercent,
                barColor = COLOR_PINK,
            )
            appendMetricBarLine(
                w = w,
                inner = inner,
                borderColor = COLOR_BORDER_MEM,
                label = "Avail",
                valueText = formatBytes(snap.memory.freeBytes),
                percent = availPct,
                barColor = COLOR_GREEN,
            )
            if (snap.memory.cachedBytes != null) {
                appendMetricBarLine(
                    w = w,
                    inner = inner,
                    borderColor = COLOR_BORDER_MEM,
                    label = "Cache",
                    valueText = formatBytes(snap.memory.cachedBytes),
                    percent = cachedPct,
                    barColor = COLOR_CYAN,
                )
            }
            if (snap.memory.buffersBytes != null) {
                appendMetricBarLine(
                    w = w,
                    inner = inner,
                    borderColor = COLOR_BORDER_MEM,
                    label = "Buff",
                    valueText = formatBytes(snap.memory.buffersBytes),
                    percent = buffPct,
                    barColor = COLOR_AMBER,
                )
            }
            if (snap.memory.swapTotalBytes != null && snap.memory.swapTotalBytes > 0L) {
                val swUsed = snap.memory.swapUsedBytes ?: 0L
                appendMetricBarLine(
                    w = w,
                    inner = inner,
                    borderColor = COLOR_BORDER_MEM,
                    label = "Swap",
                    valueText = "${formatBytes(swUsed)}/${formatBytes(snap.memory.swapTotalBytes)}",
                    percent = swapPct,
                    barColor = COLOR_VIOLET,
                )
            }
            // JVM + Native heap
            val heapLine = buildString {
                append("Heap JVM ")
                append(formatBytes(snap.app.heapUsedBytes))
                append('/')
                append(formatBytes(snap.app.heapMaxBytes))
                if (snap.app.nativeHeapUsedBytes > 0L) {
                    append("  Nat ")
                    append(formatBytes(snap.app.nativeHeapUsedBytes))
                }
            }
            appendBoxLine(w, COLOR_BORDER_MEM) {
                val txt = fitText(heapLine, inner)
                withStyle(SpanStyle(color = COLOR_DIM)) { append(txt) }
                append(" ".repeat((inner - txt.length).coerceAtLeast(0)))
            }
            // Gráfico Braille RAM (2 filas)
            val memBraille = renderBrailleGraph(ramHistory, inner, 2)
            memBraille.forEachIndexed { idx, line ->
                val col = if (idx == 0) COLOR_PINK else COLOR_BORDER_MEM
                appendBoxLine(w, COLOR_BORDER_MEM) {
                    withStyle(SpanStyle(color = col)) { append(line) }
                }
            }
            appendRoundedBottom(w, COLOR_BORDER_MEM)
            append('\n')

            // ── 3. PANEL DISKS & BATTERY ───────────────────────────────────────────
            val batPct = snap.battery.percent
            val diskBatRight = buildString {
                if (batPct != null) append("BAT ${batPct}%")
                else append("BAT N/A")
                snap.battery.plugged?.let { append(" · $it") }
            }
            appendRoundedTop("disks & battery", diskBatRight, w, COLOR_BORDER_DISK)

            appendMetricBarLine(
                w = w,
                inner = inner,
                borderColor = COLOR_BORDER_DISK,
                label = "/data",
                valueText = "${formatBytes(snap.storage.usedBytes)}/${formatBytes(snap.storage.totalBytes)}",
                percent = snap.storage.usedPercent,
                barColor = thermalColor(snap.storage.usedPercent),
            )
            val freeLine = "Free  ${formatBytes(snap.storage.freeBytes)} available on /data"
            appendBoxLine(w, COLOR_BORDER_DISK) {
                val txt = fitText(freeLine, inner)
                withStyle(SpanStyle(color = COLOR_DIM)) { append(txt) }
                append(" ".repeat((inner - txt.length).coerceAtLeast(0)))
            }

            // Barra de batería + estado/fuente
            val batStatus = buildString {
                append(snap.battery.status)
                snap.battery.plugged?.let { src ->
                    if (!snap.battery.status.equals(src, ignoreCase = true)) {
                        append(' ')
                        append(src)
                    }
                }
            }
            appendMetricBarLine(
                w = w,
                inner = inner,
                borderColor = COLOR_BORDER_DISK,
                label = "Bat",
                valueText = if (batPct != null) "${batPct}%" else "N/A",
                percent = batPct?.toFloat(),
                barColor = batteryColor(batPct, snap.battery.charging),
            )
            val telemetryParts = buildList {
                add(batStatus)
                snap.battery.tempC?.let { add(String.format(Locale.US, "%.1f°C", it)) }
                snap.battery.voltageMv?.let { add("${it}mV") }
                snap.battery.currentMa?.let { add("${it}mA") }
                snap.battery.powerWatts?.let { add(String.format(Locale.US, "%.2fW", it)) }
            }
            appendBoxLine(w, COLOR_BORDER_DISK) {
                val txt = fitText(telemetryParts.joinToString(" · "), inner)
                withStyle(SpanStyle(color = COLOR_TEXT)) { append(txt) }
                append(" ".repeat((inner - txt.length).coerceAtLeast(0)))
            }
            appendRoundedBottom(w, COLOR_BORDER_DISK)
            append('\n')

            // ── 4. PANEL PROC (SELF) ───────────────────────────────────────────────
            val procRight = "PID ${snap.app.pid} · ${snap.app.activeThreads} thr"
            appendRoundedTop("proc (self)", procRight, w, COLOR_BORDER_PROC)

            // Cabecera de tabla de hilos
            appendBoxLine(w, COLOR_BORDER_PROC) {
                val header = formatThreadHeader(inner)
                withStyle(SpanStyle(color = COLOR_BORDER_PROC, fontWeight = FontWeight.Bold)) {
                    append(header)
                }
                append(" ".repeat((inner - header.length).coerceAtLeast(0)))
            }

            val threads = snap.app.threads
                .sortedWith(compareBy<AppThreadInfo>({ threadStateRank(it.state) }, { -it.priority }, { it.id }))
                .take(10)
            if (threads.isEmpty()) {
                appendBoxLine(w, COLOR_BORDER_PROC) {
                    val txt = fitText("No thread details available", inner)
                    withStyle(SpanStyle(color = COLOR_DIM)) { append(txt) }
                    append(" ".repeat((inner - txt.length).coerceAtLeast(0)))
                }
            } else {
                for (t in threads) {
                    val stateChar = shortState(t.state)
                    val stateColor = when (stateChar) {
                        "R" -> COLOR_GREEN
                        "B" -> COLOR_RED
                        "W", "T" -> COLOR_DIM
                        else -> COLOR_CYAN
                    }
                    appendBoxLine(w, COLOR_BORDER_PROC) {
                        val tidCol = t.id.toString().takeLast(5).padStart(5)
                        val priCol = t.priority.toString().padStart(2)
                        val fixedPrefixLen = 5 + 1 + 1 + 1 + 2 + 1 // "12345 R 10 "
                        val nameW = (inner - fixedPrefixLen).coerceAtLeast(4)
                        val nameCol = fitText(t.name, nameW)
                        withStyle(SpanStyle(color = COLOR_DIM)) { append(tidCol) }
                        append(' ')
                        withStyle(SpanStyle(color = stateColor, fontWeight = FontWeight.Bold)) { append(stateChar) }
                        append(' ')
                        withStyle(SpanStyle(color = COLOR_AMBER)) { append(priCol) }
                        append(' ')
                        withStyle(SpanStyle(color = COLOR_TEXT)) { append(nameCol) }
                        val used = fixedPrefixLen + nameCol.length
                        if (used < inner) append(" ".repeat(inner - used))
                    }
                }
            }

            // Nota honesta (1 línea) + pie con info del sistema/estado
            val note = fitText("Android hides other apps' processes (no root)", inner)
            appendBoxLine(w, COLOR_BORDER_PROC) {
                withStyle(SpanStyle(color = COLOR_DIM)) { append(note) }
                append(" ".repeat((inner - note.length).coerceAtLeast(0)))
            }
            val footerStatus = buildString {
                if (paused) append("PAUSED · ")
                append("${intervalMs}ms · up ${formatUptime(snap.uptimeMillis)} · $clockText")
            }
            val footerFit = fitText(footerStatus, inner)
            appendBoxLine(w, COLOR_BORDER_PROC) {
                withStyle(SpanStyle(color = if (paused) COLOR_AMBER else COLOR_DIM)) { append(footerFit) }
                append(" ".repeat((inner - footerFit.length).coerceAtLeast(0)))
            }
            appendRoundedBottom(w, COLOR_BORDER_PROC)
        }
    }

    private fun brailleThermalRowColor(rowIdx: Int, totalRows: Int): Color {
        if (totalRows <= 1) return COLOR_GREEN
        val fracFromTop = rowIdx.toFloat() / (totalRows - 1).toFloat()
        return when {
            fracFromTop <= 0.25f -> COLOR_RED
            fracFromTop <= 0.55f -> COLOR_AMBER
            fracFromTop <= 0.80f -> COLOR_CYAN
            else -> COLOR_GREEN
        }
    }

    private fun AnnotatedString.Builder.appendCoreCell(
        cpu: CpuMetrics,
        freqByCore: Map<Int, io.github.cyberdi3go.penguinshell.system.CpuCoreFreq>,
        coreIndex: Int,
        width: Int,
    ) {
        val label = "C$coreIndex".padEnd(3)
        val usage = cpu.perCoreUsage.getOrNull(coreIndex)
        val cf = freqByCore[coreIndex]
        val freqPct = if (cf?.curMhz != null && cf.maxMhz != null && cf.maxMhz > 0) {
            (cf.curMhz.toFloat() / cf.maxMhz.toFloat()) * 100f
        } else null
        val pct = usage ?: freqPct
        val rightVal = when {
            usage != null && cf?.curMhz != null && width >= 20 ->
                String.format(Locale.US, "%3.0f%% %s", usage, formatMhz(cf.curMhz))
            usage != null -> String.format(Locale.US, "%3.0f%%", usage)
            cf?.curMhz != null -> formatMhz(cf.curMhz).padStart(5)
            else -> "N/A".padStart(4)
        }
        val barSpace = (width - label.length - rightVal.length - 2).coerceAtLeast(2)
        val bar = formatBar(pct, barSpace)
        val used = label.length + 1 + bar.length + 1 + rightVal.length
        val trimmedVal = if (used > width) fitText(rightVal, (width - label.length - bar.length - 2).coerceAtLeast(1)) else rightVal
        val finalUsed = label.length + 1 + bar.length + 1 + trimmedVal.length

        withStyle(SpanStyle(color = COLOR_DIM, fontWeight = FontWeight.Bold)) { append(label) }
        append(' ')
        withStyle(SpanStyle(color = thermalColor(pct))) { append(bar) }
        append(' ')
        withStyle(SpanStyle(color = COLOR_TEXT)) { append(trimmedVal) }
        if (finalUsed < width) append(" ".repeat(width - finalUsed))
    }

    private fun AnnotatedString.Builder.appendMetricBarLine(
        w: Int,
        inner: Int,
        borderColor: Color,
        label: String,
        valueText: String,
        percent: Float?,
        barColor: Color,
    ) {
        val lbl = label.padEnd(6).take(6)
        val maxValW = (inner - lbl.length - 6).coerceAtLeast(4)
        val valFit = fitText(valueText, minOf(inner / 2, maxValW).coerceAtLeast(4))
        val barW = (inner - lbl.length - valFit.length - 2).coerceAtLeast(2)
        val bar = formatBar(percent, barW)
        val used = lbl.length + 1 + bar.length + 1 + valFit.length
        appendBoxLine(w, borderColor) {
            withStyle(SpanStyle(color = COLOR_TEXT)) { append(lbl) }
            append(' ')
            withStyle(SpanStyle(color = barColor)) { append(bar) }
            append(' ')
            withStyle(SpanStyle(color = COLOR_DIM)) { append(valFit) }
            if (used < inner) append(" ".repeat(inner - used))
        }
    }

    private fun formatThreadHeader(inner: Int): String {
        val base = "  TID S PR NAME"
        return fitText(base, inner)
    }

    private fun shortState(state: String): String = when (state.uppercase(Locale.US)) {
        "RUNNABLE" -> "R"
        "WAITING" -> "W"
        "TIMED_WAITING" -> "T"
        "BLOCKED" -> "B"
        "NEW" -> "N"
        "TERMINATED" -> "X"
        else -> state.take(1).uppercase(Locale.US).ifEmpty { "?" }
    }

    private fun threadStateRank(state: String): Int = when (state.uppercase(Locale.US)) {
        "RUNNABLE" -> 0
        "BLOCKED" -> 1
        "TIMED_WAITING" -> 2
        "WAITING" -> 3
        else -> 4
    }

    private fun AnnotatedString.Builder.appendRoundedTop(title: String, right: String, w: Int, color: Color) {
        val leftTag = "╭─ $title "
        val rightTag = if (right.isNotEmpty()) " $right ─╮" else "╮"
        val fill = w - leftTag.length - rightTag.length
        if (fill >= 1) {
            withStyle(SpanStyle(color = color)) { append("╭─ ") }
            withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append(title) }
            withStyle(SpanStyle(color = color)) {
                append(' ')
                append("─".repeat(fill))
                append(' ')
            }
            withStyle(SpanStyle(color = COLOR_TEXT)) { append(right) }
            withStyle(SpanStyle(color = color)) { append(" ─╮") }
        } else {
            val combined = fitText("$title $right".trim(), (w - 4).coerceAtLeast(1))
            val rem = (w - 3 - combined.length).coerceAtLeast(0)
            withStyle(SpanStyle(color = color)) { append("╭─") }
            withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append(combined) }
            withStyle(SpanStyle(color = color)) {
                append("─".repeat(rem))
                append('╮')
            }
        }
        append('\n')
    }

    private fun AnnotatedString.Builder.appendRoundedBottom(w: Int, color: Color) {
        withStyle(SpanStyle(color = color)) {
            append('╰')
            append("─".repeat((w - 2).coerceAtLeast(0)))
            append('╯')
        }
    }

    private fun AnnotatedString.Builder.appendBoxLine(
        w: Int,
        borderColor: Color,
        content: AnnotatedString.Builder.() -> Unit,
    ) {
        val inner = (w - 2).coerceAtLeast(0)
        withStyle(SpanStyle(color = borderColor)) { append('│') }
        val start = length
        content()
        val written = length - start
        if (written < inner) append(" ".repeat(inner - written))
        withStyle(SpanStyle(color = borderColor)) { append('│') }
        append('\n')
    }

    private fun fitText(text: String, maxLen: Int): String =
        if (maxLen <= 0) "" else if (text.length <= maxLen) text else text.take(maxLen)
}

/**
 * Monitor moderno en vivo estilo `btop++` a pantalla completa.
 * Controles táctiles y teclado: `-` / `+` intervalo (500ms / 1s / 2s), `p` pausa, `q` / Esc / Atrás salir.
 */
@Composable
fun BtopOverlay(
    fontSizeSp: Float,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val quitDesc = stringResource(R.string.btop_quit_desc)

    var snapshot by remember { mutableStateOf<SystemSnapshot?>(null) }
    var cpuHistory by remember { mutableStateOf<List<Float>>(emptyList()) }
    var ramHistory by remember { mutableStateOf<List<Float>>(emptyList()) }
    var clockText by remember { mutableStateOf(formatBtopClock()) }
    var intervalMs by remember { mutableLongStateOf(1000L) }
    var paused by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        keyboard?.hide()
        SystemMonitor.resetCpuDelta()
        onDispose { SystemMonitor.resetCpuDelta() }
    }

    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
    }

    LaunchedEffect(context, intervalMs, paused) {
        while (isActive) {
            if (!paused || snapshot == null) {
                val snap = withContext(Dispatchers.Default) { SystemMonitor.snapshot(context) }
                snapshot = snap
                clockText = formatBtopClock(snap.timestampMillis)
                val (cpuPct, _) = BtopFormatter.effectiveCpuPercent(snap.cpu)
                if (cpuPct != null) {
                    cpuHistory = (cpuHistory + cpuPct).takeLast(BtopFormatter.HISTORY_CAPACITY)
                }
                ramHistory = (ramHistory + snap.memory.usedPercent).takeLast(BtopFormatter.HISTORY_CAPACITY)
            } else {
                clockText = formatBtopClock()
            }
            delay(intervalMs)
        }
    }

    val effectiveSp = (fontSizeSp - 2.5f).coerceIn(10f, 15f)
    val monoStyle = remember(effectiveSp) {
        TextStyle(
            fontFamily = TermFont,
            fontSize = effectiveSp.sp,
            lineHeight = (effectiveSp * 1.24f).sp,
            color = BtopFormatter.COLOR_TEXT,
        )
    }
    val barStyle = remember {
        TextStyle(
            fontFamily = TermFont,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = BtopFormatter.COLOR_TEXT,
        )
    }
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val charWidthPx = remember(monoStyle) { measurer.measure("M", monoStyle).size.width.coerceAtLeast(1) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BtopFormatter.COLOR_BG)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    e.key == Key.Q || e.key == Key.Escape || (e.isCtrlPressed && e.key == Key.C) -> {
                        onExit(); true
                    }
                    e.key == Key.P -> {
                        paused = !paused; true
                    }
                    e.key == Key.Minus || e.key == Key.NumPadSubtract -> {
                        intervalMs = BtopFormatter.nextInterval(intervalMs, -1); true
                    }
                    e.key == Key.Plus || e.key == Key.Equals || e.key == Key.NumPadAdd -> {
                        intervalMs = BtopFormatter.nextInterval(intervalMs, +1); true
                    }
                    else -> false
                }
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        // Cabecera superior interactiva btop++: título, modelo/SoC, hora, - 1000ms +, [p], [q]
        val hwLabel = remember(snapshot) {
            snapshot?.let { s ->
                s.socModel?.takeIf { it.isNotBlank() }
                    ?: s.deviceModel.takeIf { it.isNotBlank() }
                    ?: "Android ${s.androidRelease}"
            } ?: ""
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = "btop",
                    style = barStyle.copy(color = BtopFormatter.COLOR_BORDER_CPU, fontWeight = FontWeight.Bold, fontSize = 13.sp),
                )
                if (hwLabel.isNotEmpty()) {
                    BasicText(
                        text = " · ${hwLabel.take(16)}",
                        style = barStyle.copy(color = BtopFormatter.COLOR_DIM),
                        maxLines = 1,
                    )
                }
            }
            BasicText(
                text = clockText,
                style = barStyle.copy(color = BtopFormatter.COLOR_CYAN, fontWeight = FontWeight.Bold),
            )
        }

        // Barra de controles táctiles (- 1000ms +, [p] pause, [q] quit)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = " - ",
                    style = barStyle.copy(color = BtopFormatter.COLOR_CYAN, fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clickable(role = Role.Button) {
                            intervalMs = BtopFormatter.nextInterval(intervalMs, -1)
                        }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                )
                BasicText(
                    text = "${intervalMs}ms",
                    style = barStyle.copy(color = BtopFormatter.COLOR_TEXT),
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
                BasicText(
                    text = " + ",
                    style = barStyle.copy(color = BtopFormatter.COLOR_CYAN, fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clickable(role = Role.Button) {
                            intervalMs = BtopFormatter.nextInterval(intervalMs, +1)
                        }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = if (paused) "[p] RESUME" else "[p] pause",
                    style = barStyle.copy(
                        color = if (paused) BtopFormatter.COLOR_AMBER else BtopFormatter.COLOR_DIM,
                        fontWeight = if (paused) FontWeight.Bold else FontWeight.Normal,
                    ),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clickable(role = Role.Button) { paused = !paused }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
                BasicText(
                    text = "[q] quit",
                    style = barStyle.copy(color = BtopFormatter.COLOR_RED, fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clickable(role = Role.Button) { onExit() }
                        .semantics { contentDescription = quitDesc }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            val cols = (constraints.maxWidth / charWidthPx).coerceIn(28, 96)
            val snap = snapshot
            if (snap == null) {
                BasicText(
                    text = "Sampling system metrics…",
                    style = monoStyle.copy(color = BtopFormatter.COLOR_DIM),
                )
            } else {
                val rendered = remember(snap, cpuHistory, ramHistory, cols, clockText, paused, intervalMs) {
                    BtopFormatter.render(
                        snap = snap,
                        cpuHistory = cpuHistory,
                        ramHistory = ramHistory,
                        cols = cols,
                        clockText = clockText,
                        paused = paused,
                        intervalMs = intervalMs,
                    )
                }
                BasicText(
                    text = rendered,
                    style = monoStyle,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}

private fun formatBtopClock(millis: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(millis))
