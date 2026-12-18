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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cyberdi3go.penguinshell.R
import io.github.cyberdi3go.penguinshell.system.AppThreadInfo
import io.github.cyberdi3go.penguinshell.system.SystemMonitor
import io.github.cyberdi3go.penguinshell.system.SystemSnapshot
import io.github.cyberdi3go.penguinshell.ui.components.TermFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/** Columnas ordenables de la tabla clásica de `htop`. */
enum class HtopSortColumn(val label: String) {
    TID("TID"),
    PRI("PRI"),
    STATE("S"),
    NAME("NAME");

    fun next(): HtopSortColumn {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

/**
 * Formateo puro estilo clásico `htop` de Linux (barras ASCII `[||||| 28.4%]` en 2 columnas
 * por núcleo, `Mem[...]` segmentada, `Swp[...]`, `Tasks`, `Load average`, `Uptime`, `Battery`,
 * ordenación y filtrado de hilos reales del proceso). 100 % JVM-testeable, 0 datos inventados.
 */
object HtopFormatter {

    val COLOR_BG = Color(0xFF000000)
    val COLOR_TEXT = Color(0xFFE6E6E6)
    val COLOR_DIM = Color(0xFF808080)
    val COLOR_GREEN = Color(0xFF3DDC84)
    val COLOR_CYAN = Color(0xFF00D7D7)
    val COLOR_BLUE = Color(0xFF5C9CFF)
    val COLOR_YELLOW = Color(0xFFFFD54F)
    val COLOR_RED = Color(0xFFFF5555)
    val COLOR_HEADER_BG = Color(0xFF2EA043)
    val COLOR_HEADER_SORT_BG = Color(0xFF00C8C8)
    val COLOR_HEADER_FG = Color(0xFF000000)
    val COLOR_FKEY_BG = Color(0xFF00B8B8)
    val COLOR_FKEY_FG = Color(0xFF000000)

    fun shortState(state: String): String = when (state.uppercase(Locale.US)) {
        "RUNNABLE" -> "R"
        "WAITING" -> "W"
        "TIMED_WAITING" -> "T"
        "BLOCKED" -> "B"
        "NEW" -> "N"
        "TERMINATED" -> "X"
        else -> state.take(1).uppercase(Locale.US).ifEmpty { "?" }
    }

    /** Filtra y ordena la lista de hilos reales del proceso. */
    fun filterAndSort(
        threads: List<AppThreadInfo>,
        sortColumn: HtopSortColumn,
        ascending: Boolean,
        filterQuery: String,
    ): List<AppThreadInfo> {
        val q = filterQuery.trim()
        val filtered = if (q.isEmpty()) {
            threads
        } else {
            threads.filter { t ->
                t.name.contains(q, ignoreCase = true) ||
                    t.id.toString().contains(q) ||
                    shortState(t.state).equals(q, ignoreCase = true) ||
                    t.state.contains(q, ignoreCase = true)
            }
        }
        val comparator: Comparator<AppThreadInfo> = when (sortColumn) {
            HtopSortColumn.TID -> compareBy<AppThreadInfo> { it.id }
            HtopSortColumn.PRI -> compareBy<AppThreadInfo> { it.priority }.thenBy { it.id }
            HtopSortColumn.STATE -> compareBy<AppThreadInfo> { shortState(it.state) }.thenBy { it.id }
            HtopSortColumn.NAME -> compareBy<AppThreadInfo> { it.name.lowercase(Locale.US) }.thenBy { it.id }
        }
        return if (ascending) filtered.sortedWith(comparator) else filtered.sortedWith(comparator.reversed())
    }

    /** Renderiza la cabecera completa clásica de `htop` (núcleos 2 col + Mem/Swp + Tasks/Load/Uptime/Bat). */
    fun renderHeader(snap: SystemSnapshot, cols: Int): AnnotatedString {
        val w = cols.coerceIn(24, 120)
        return buildAnnotatedString {
            // 1. Rejilla de núcleos en 2 columnas estilo htop (1..half | half+1..N)
            val coreCount = snap.cpu.cores.coerceAtLeast(snap.cpu.coreFreqs.size).coerceAtLeast(1)
            val freqByCore = snap.cpu.coreFreqs.associateBy { it.core }
            val twoCols = w >= 34 && coreCount >= 2
            if (twoCols) {
                val half = (coreCount + 1) / 2
                val colW = (w - 2) / 2
                val rightW = w - colW - 2
                for (r in 0 until half) {
                    val leftIdx = r
                    val rightIdx = r + half
                    appendCoreMeter(snap, freqByCore, leftIdx, colW)
                    if (rightIdx < coreCount) {
                        append("  ")
                        appendCoreMeter(snap, freqByCore, rightIdx, rightW)
                    }
                    append('\n')
                }
            } else {
                for (i in 0 until coreCount) {
                    appendCoreMeter(snap, freqByCore, i, w)
                    append('\n')
                }
            }

            // 2. Barras Mem[...] y Swp[...] + bloque de resumen
            val stats = buildStatsLines(snap)
            val sideBySide = w >= 64
            if (sideBySide) {
                val leftW = (w * 0.56f).roundToInt().coerceAtLeast(28)
                val rightW = (w - leftW - 2).coerceAtLeast(16)
                appendMemMeter(snap, leftW)
                append("  ")
                appendStatLine(stats.getOrNull(0), rightW)
                append('\n')

                appendSwpMeter(snap, leftW)
                append("  ")
                appendStatLine(stats.getOrNull(1), rightW)
                append('\n')

                for (i in 2 until stats.size) {
                    append(" ".repeat(leftW))
                    append("  ")
                    appendStatLine(stats[i], rightW)
                    if (i < stats.lastIndex) append('\n')
                }
            } else {
                appendMemMeter(snap, w)
                append('\n')
                appendSwpMeter(snap, w)
                append('\n')
                stats.forEachIndexed { idx, pair ->
                    appendStatLine(pair, w)
                    if (idx < stats.lastIndex) append('\n')
                }
            }
        }
    }

    private fun buildStatsLines(snap: SystemSnapshot): List<Pair<String, String>> {
        val tasksVal = "1 proc, ${snap.app.activeThreads} thr (self)"
        val loadVal = snap.cpu.loadAverage?.let { (l1, l5, l15) ->
            String.format(Locale.US, "%.2f %.2f %.2f", l1, l5, l15)
        } ?: "N/A"
        val uptimeVal = BtopFormatter.formatUptime(snap.uptimeMillis)
        val batVal = buildString {
            val pct = snap.battery.percent
            if (pct != null) append("${pct}% ${snap.battery.status}")
            else append(snap.battery.status)
            snap.battery.plugged?.let { src ->
                if (!snap.battery.status.equals(src, ignoreCase = true)) append(" ($src)")
            }
            snap.battery.tempC?.let { append(String.format(Locale.US, " %.1f°C", it)) }
        }
        return listOf(
            "Tasks: " to tasksVal,
            "Load average: " to loadVal,
            "Uptime: " to uptimeVal,
            "Battery: " to batVal,
        )
    }

    private fun AnnotatedString.Builder.appendStatLine(pair: Pair<String, String>?, maxW: Int) {
        if (pair == null || maxW <= 0) return
        val (label, value) = pair
        val lbl = label.take(maxW)
        val rem = (maxW - lbl.length).coerceAtLeast(0)
        withStyle(SpanStyle(color = COLOR_CYAN)) { append(lbl) }
        if (rem > 0) {
            withStyle(SpanStyle(color = COLOR_TEXT, fontWeight = FontWeight.Bold)) {
                append(value.take(rem))
            }
        }
    }

    private fun AnnotatedString.Builder.appendCoreMeter(
        snap: SystemSnapshot,
        freqByCore: Map<Int, io.github.cyberdi3go.penguinshell.system.CpuCoreFreq>,
        coreIndex: Int,
        width: Int,
    ) {
        val coreNum = "${coreIndex + 1}".padStart(2)
        val usage = snap.cpu.perCoreUsage.getOrNull(coreIndex)
        val cf = freqByCore[coreIndex]
        val freqPct = if (cf?.curMhz != null && cf.maxMhz != null && cf.maxMhz > 0) {
            (cf.curMhz.toFloat() / cf.maxMhz.toFloat()) * 100f
        } else null
        val pct = usage ?: freqPct
        val rightLabel = when {
            usage != null -> String.format(Locale.US, "%5.1f%%", usage)
            cf?.curMhz != null -> "${cf.curMhz}M".padStart(6)
            else -> "  N/A"
        }

        // Format: " 1[||||||    28.4%]"
        val innerW = (width - coreNum.length - 2).coerceAtLeast(4)
        val suffix = rightLabel.take(innerW)
        val barSlots = (innerW - suffix.length).coerceAtLeast(0)
        val filled = if (pct != null && barSlots > 0) {
            ((pct.coerceIn(0f, 100f) / 100f) * barSlots).roundToInt().coerceIn(0, barSlots)
        } else 0

        withStyle(SpanStyle(color = COLOR_CYAN, fontWeight = FontWeight.Bold)) { append(coreNum) }
        withStyle(SpanStyle(color = COLOR_TEXT)) { append('[') }
        if (filled > 0) {
            // Estilo htop clásico: verde base, cian tramo medio, rojo pico alto
            val greenEnd = (barSlots * 0.60f).roundToInt()
            val cyanEnd = (barSlots * 0.85f).roundToInt()
            val greenCnt = filled.coerceAtMost(greenEnd)
            val cyanCnt = (filled - greenCnt).coerceAtMost((cyanEnd - greenEnd).coerceAtLeast(0))
            val redCnt = (filled - greenCnt - cyanCnt).coerceAtLeast(0)
            if (greenCnt > 0) withStyle(SpanStyle(color = COLOR_GREEN)) { append("|".repeat(greenCnt)) }
            if (cyanCnt > 0) withStyle(SpanStyle(color = COLOR_CYAN)) { append("|".repeat(cyanCnt)) }
            if (redCnt > 0) withStyle(SpanStyle(color = COLOR_RED)) { append("|".repeat(redCnt)) }
        }
        val empty = (barSlots - filled).coerceAtLeast(0)
        if (empty > 0) append(" ".repeat(empty))
        withStyle(SpanStyle(color = if (pct == null) COLOR_DIM else COLOR_TEXT)) { append(suffix) }
        withStyle(SpanStyle(color = COLOR_TEXT)) { append(']') }
    }

    private fun AnnotatedString.Builder.appendMemMeter(snap: SystemSnapshot, width: Int) {
        val total = snap.memory.totalBytes.coerceAtLeast(1L)
        val used = snap.memory.usedBytes.coerceAtLeast(0L)
        val buffers = (snap.memory.buffersBytes ?: 0L).coerceAtLeast(0L)
        val cached = (snap.memory.cachedBytes ?: 0L).coerceAtLeast(0L)
        val active = (used - buffers - cached).coerceAtLeast(0L)
        val suffix = "${BtopFormatter.formatBytes(used)}/${BtopFormatter.formatBytes(total)}"

        val prefix = "Mem"
        val innerW = (width - prefix.length - 2).coerceAtLeast(4)
        val fitSuffix = suffix.take(innerW)
        val barSlots = (innerW - fitSuffix.length).coerceAtLeast(0)

        val activeBars = ((active.toDouble() / total) * barSlots).roundToInt().coerceIn(0, barSlots)
        val bufBars = ((buffers.toDouble() / total) * barSlots).roundToInt().coerceIn(0, barSlots - activeBars)
        val cacheBars = ((cached.toDouble() / total) * barSlots).roundToInt().coerceIn(0, barSlots - activeBars - bufBars)
        val emptyBars = (barSlots - activeBars - bufBars - cacheBars).coerceAtLeast(0)

        withStyle(SpanStyle(color = COLOR_CYAN, fontWeight = FontWeight.Bold)) { append(prefix) }
        withStyle(SpanStyle(color = COLOR_TEXT)) { append('[') }
        if (activeBars > 0) withStyle(SpanStyle(color = COLOR_GREEN)) { append("|".repeat(activeBars)) }
        if (bufBars > 0) withStyle(SpanStyle(color = COLOR_BLUE)) { append("|".repeat(bufBars)) }
        if (cacheBars > 0) withStyle(SpanStyle(color = COLOR_YELLOW)) { append("|".repeat(cacheBars)) }
        if (emptyBars > 0) append(" ".repeat(emptyBars))
        withStyle(SpanStyle(color = COLOR_TEXT)) { append(fitSuffix) }
        withStyle(SpanStyle(color = COLOR_TEXT)) { append(']') }
    }

    private fun AnnotatedString.Builder.appendSwpMeter(snap: SystemSnapshot, width: Int) {
        val total = (snap.memory.swapTotalBytes ?: 0L).coerceAtLeast(0L)
        val used = (snap.memory.swapUsedBytes ?: 0L).coerceAtLeast(0L)
        val suffix = if (total > 0L) {
            "${BtopFormatter.formatBytes(used)}/${BtopFormatter.formatBytes(total)}"
        } else {
            "0B/0B"
        }
        val prefix = "Swp"
        val innerW = (width - prefix.length - 2).coerceAtLeast(4)
        val fitSuffix = suffix.take(innerW)
        val barSlots = (innerW - fitSuffix.length).coerceAtLeast(0)
        val filled = if (total > 0L && barSlots > 0) {
            ((used.toDouble() / total) * barSlots).roundToInt().coerceIn(0, barSlots)
        } else 0
        val empty = (barSlots - filled).coerceAtLeast(0)

        withStyle(SpanStyle(color = COLOR_CYAN, fontWeight = FontWeight.Bold)) { append(prefix) }
        withStyle(SpanStyle(color = COLOR_TEXT)) { append('[') }
        if (filled > 0) withStyle(SpanStyle(color = COLOR_RED)) { append("|".repeat(filled)) }
        if (empty > 0) append(" ".repeat(empty))
        withStyle(SpanStyle(color = if (total == 0L) COLOR_DIM else COLOR_TEXT)) { append(fitSuffix) }
        withStyle(SpanStyle(color = COLOR_TEXT)) { append(']') }
    }

    /** Texto de ayuda inline de `F1Help`. */
    fun helpLines(): List<String> = listOf(
        "htop — PenguinShell (classic Linux process/thread viewer)",
        "",
        "  F1         Toggle this help screen",
        "  F2 / F6    Cycle sort column (TID / PRI / S / NAME)",
        "  Tap header Sort by tapped column or flip direction",
        "  F3 / /     Filter threads by name, TID, or state",
        "  F5         Force immediate metrics refresh",
        "  F10 / q    Quit back to terminal",
        "",
        "Thread states: R=Runnable  W=Waiting  T=Timed  B=Blocked  N=New",
        "Note: Android without root hides other apps' processes; only",
        "this launcher's real PID threads and device telemetry are shown.",
        "",
        "Tap anywhere or press F1 / Esc to close help.",
    )
}

/**
 * Monitor clásico interactivo estilo Linux `htop` a pantalla completa.
 * Estética completamente distinta de `btop`: terminal negra clásica, barras ASCII `[|||||]`,
 * tabla con barra de cabecera invertida verde/cian ordenable y filtrable, y barra inferior
 * táctil `F1Help F2Sort F3Filter F5Refresh F10Quit`.
 */
@Composable
fun HtopOverlay(
    fontSizeSp: Float,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val rootFocus = remember { FocusRequester() }
    val filterFocus = remember { FocusRequester() }
    val quitDesc = stringResource(R.string.htop_quit_desc)

    var snapshot by remember { mutableStateOf<SystemSnapshot?>(null) }
    var sortCol by remember { mutableStateOf(HtopSortColumn.TID) }
    var sortAsc by remember { mutableStateOf(true) }
    var filtering by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }
    var showHelp by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    fun selectSort(col: HtopSortColumn) {
        if (sortCol == col) sortAsc = !sortAsc
        else {
            sortCol = col
            sortAsc = col != HtopSortColumn.PRI
        }
    }

    DisposableEffect(Unit) {
        keyboard?.hide()
        SystemMonitor.resetCpuDelta()
        onDispose { SystemMonitor.resetCpuDelta() }
    }

    LaunchedEffect(filtering) {
        if (filtering) {
            runCatching { filterFocus.requestFocus() }
        } else {
            keyboard?.hide()
            runCatching { rootFocus.requestFocus() }
        }
    }

    LaunchedEffect(context, refreshTick) {
        while (isActive) {
            snapshot = withContext(Dispatchers.Default) { SystemMonitor.snapshot(context) }
            delay(1000L)
        }
    }

    val effectiveSp = (fontSizeSp - 2.5f).coerceIn(10f, 14.5f)
    val monoStyle = remember(effectiveSp) {
        TextStyle(
            fontFamily = TermFont,
            fontSize = effectiveSp.sp,
            lineHeight = (effectiveSp * 1.25f).sp,
            color = HtopFormatter.COLOR_TEXT,
        )
    }
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val charWidthPx = remember(monoStyle) { measurer.measure("M", monoStyle).size.width.coerceAtLeast(1) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HtopFormatter.COLOR_BG)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (showHelp) {
                    if (e.key == Key.F1 || e.key == Key.Escape || e.key == Key.Enter || e.key == Key.Q) {
                        showHelp = false
                        return@onPreviewKeyEvent true
                    }
                }
                when {
                    e.key == Key.F10 || (e.isCtrlPressed && e.key == Key.C) -> {
                        onExit(); true
                    }
                    e.key == Key.Escape -> {
                        if (filtering) {
                            filtering = false
                            filterQuery = ""
                        } else {
                            onExit()
                        }
                        true
                    }
                    !filtering && e.key == Key.Q -> {
                        onExit(); true
                    }
                    e.key == Key.F1 -> {
                        showHelp = !showHelp; true
                    }
                    e.key == Key.F2 || e.key == Key.F6 -> {
                        sortCol = sortCol.next(); true
                    }
                    e.key == Key.F3 || (!filtering && e.key == Key.Slash) -> {
                        filtering = !filtering
                        if (!filtering) filterQuery = ""
                        true
                    }
                    e.key == Key.F5 -> {
                        refreshTick++; true
                    }
                    else -> false
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            // Cabecera clásica de medidores htop
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val cols = (constraints.maxWidth / charWidthPx).coerceIn(28, 100)
                val snap = snapshot
                if (snap == null) {
                    BasicText(
                        text = "Loading htop metrics…",
                        style = monoStyle.copy(color = HtopFormatter.COLOR_DIM),
                    )
                } else {
                    val headerText = remember(snap, cols) { HtopFormatter.renderHeader(snap, cols) }
                    BasicText(text = headerText, style = monoStyle, softWrap = false)
                }
            }

            Spacer(Modifier.height(6.dp))

            // Barra de cabecera de tabla INVERTIDA (verde sólida, columna ordenada en cian)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HtopFormatter.COLOR_HEADER_BG)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HtopColumnHeader(
                    label = "TID",
                    active = sortCol == HtopSortColumn.TID,
                    asc = sortAsc,
                    style = monoStyle,
                    modifier = Modifier.width(64.dp),
                    onClick = { selectSort(HtopSortColumn.TID) },
                )
                HtopColumnHeader(
                    label = "PRI",
                    active = sortCol == HtopSortColumn.PRI,
                    asc = sortAsc,
                    style = monoStyle,
                    modifier = Modifier.width(46.dp),
                    onClick = { selectSort(HtopSortColumn.PRI) },
                )
                HtopColumnHeader(
                    label = "S",
                    active = sortCol == HtopSortColumn.STATE,
                    asc = sortAsc,
                    style = monoStyle,
                    modifier = Modifier.width(34.dp),
                    onClick = { selectSort(HtopSortColumn.STATE) },
                )
                HtopColumnHeader(
                    label = "NAME",
                    active = sortCol == HtopSortColumn.NAME,
                    asc = sortAsc,
                    style = monoStyle,
                    modifier = Modifier.weight(1f),
                    onClick = { selectSort(HtopSortColumn.NAME) },
                )
            }

            // Lista scrollable de hilos reales del proceso
            val snap = snapshot
            val rows = remember(snap, sortCol, sortAsc, filterQuery) {
                HtopFormatter.filterAndSort(
                    threads = snap?.app?.threads.orEmpty(),
                    sortColumn = sortCol,
                    ascending = sortAsc,
                    filterQuery = filterQuery,
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (snap != null && rows.isEmpty()) {
                    item(key = "empty") {
                        BasicText(
                            text = if (filterQuery.isNotBlank()) "No threads matching \"$filterQuery\"" else "No thread entries available",
                            style = monoStyle.copy(color = HtopFormatter.COLOR_DIM),
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                        )
                    }
                } else {
                    items(rows, key = { it.id }) { t ->
                        val st = HtopFormatter.shortState(t.state)
                        val stColor = when (st) {
                            "R" -> HtopFormatter.COLOR_GREEN
                            "B" -> HtopFormatter.COLOR_RED
                            "W", "T" -> HtopFormatter.COLOR_DIM
                            else -> HtopFormatter.COLOR_CYAN
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicText(
                                text = t.id.toString().padStart(6),
                                style = monoStyle.copy(color = HtopFormatter.COLOR_CYAN),
                                modifier = Modifier.width(64.dp),
                                maxLines = 1,
                            )
                            BasicText(
                                text = t.priority.toString().padStart(3),
                                style = monoStyle.copy(color = HtopFormatter.COLOR_TEXT),
                                modifier = Modifier.width(46.dp),
                                maxLines = 1,
                            )
                            BasicText(
                                text = " $st ",
                                style = monoStyle.copy(color = stColor, fontWeight = FontWeight.Bold),
                                modifier = Modifier.width(34.dp),
                                maxLines = 1,
                            )
                            BasicText(
                                text = if (t.isDaemon) "${t.name} [d]" else t.name,
                                style = monoStyle.copy(color = HtopFormatter.COLOR_TEXT),
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Nota honesta de 1 línea sobre el sandbox de Android sin root
            val pidLabel = snap?.app?.pid?.toString() ?: "—"
            BasicText(
                text = "Android without root hides other apps (showing PID $pidLabel threads)",
                style = monoStyle.copy(color = HtopFormatter.COLOR_DIM, fontSize = 10.5.sp, lineHeight = 13.sp),
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            )

            // Barra de filtro inline F3
            if (filtering) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF102020))
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = "Filter: ",
                        style = monoStyle.copy(
                            color = HtopFormatter.COLOR_FKEY_FG,
                            background = HtopFormatter.COLOR_FKEY_BG,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Spacer(Modifier.width(6.dp))
                    BasicTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        singleLine = true,
                        textStyle = monoStyle.copy(color = HtopFormatter.COLOR_TEXT),
                        cursorBrush = SolidColor(HtopFormatter.COLOR_CYAN),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(filterFocus),
                    )
                    BasicText(
                        text = " [Esc] ",
                        style = monoStyle.copy(color = HtopFormatter.COLOR_RED, fontWeight = FontWeight.Bold),
                        modifier = Modifier
                            .clickable(role = Role.Button) {
                                filtering = false
                                filterQuery = ""
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
            }

            // Barra inferior clásica invertida F1..F10
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HtopFunctionKey("F1", "Help", monoStyle, Modifier.weight(1f)) { showHelp = !showHelp }
                HtopFunctionKey("F2", "Sort", monoStyle, Modifier.weight(1f)) { sortCol = sortCol.next() }
                HtopFunctionKey("F3", "Filter", monoStyle, Modifier.weight(1f)) {
                    filtering = !filtering
                    if (!filtering) filterQuery = ""
                }
                HtopFunctionKey("F5", "Refr", monoStyle, Modifier.weight(1f)) { refreshTick++ }
                HtopFunctionKey(
                    key = "F10",
                    label = "Quit",
                    style = monoStyle,
                    modifier = Modifier.weight(1f).semantics { contentDescription = quitDesc },
                    onClick = onExit,
                )
            }
        }

        // Ayuda inline clásica de F1Help
        if (showHelp) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xEE000000))
                    .clickable { showHelp = false }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0A1414))
                        .padding(14.dp),
                ) {
                    val lines = remember { HtopFormatter.helpLines() }
                    lines.forEachIndexed { idx, line ->
                        BasicText(
                            text = line,
                            style = monoStyle.copy(
                                color = if (idx == 0) HtopFormatter.COLOR_CYAN else HtopFormatter.COLOR_TEXT,
                                fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Normal,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HtopColumnHeader(
    label: String,
    active: Boolean,
    asc: Boolean,
    style: TextStyle,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val arrow = if (active) (if (asc) "▲" else "▼") else ""
    Box(
        modifier = modifier
            .background(if (active) HtopFormatter.COLOR_HEADER_SORT_BG else HtopFormatter.COLOR_HEADER_BG)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        BasicText(
            text = "$label$arrow",
            style = style.copy(color = HtopFormatter.COLOR_HEADER_FG, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    }
}

@Composable
private fun HtopFunctionKey(
    key: String,
    label: String,
    style: TextStyle,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = key,
            style = style.copy(color = HtopFormatter.COLOR_TEXT, fontSize = 11.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .background(HtopFormatter.COLOR_FKEY_BG)
                .padding(horizontal = 3.dp, vertical = 2.dp),
        ) {
            BasicText(
                text = label,
                style = style.copy(color = HtopFormatter.COLOR_FKEY_FG, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
        }
    }
}
