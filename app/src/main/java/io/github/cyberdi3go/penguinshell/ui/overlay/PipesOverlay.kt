/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.overlay

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cyberdi3go.penguinshell.R
import io.github.cyberdi3go.penguinshell.ui.LocalAnimationsEnabled
import io.github.cyberdi3go.penguinshell.ui.components.TermFont
import kotlinx.coroutines.isActive
import kotlin.random.Random

/** Estilos clásicos de tuberías Unicode (`-t 0..2`). */
enum class PipeStyle(
    val id: Int,
    val label: String,
    val vertical: Char,
    val horizontal: Char,
    val topLeft: Char,
    val topRight: Char,
    val bottomLeft: Char,
    val bottomRight: Char,
) {
    HEAVY(0, "heavy", '┃', '━', '┏', '┓', '┗', '┛'),
    DOUBLE(1, "double", '║', '═', '╔', '╗', '╚', '╝'),
    ROUNDED(2, "rounded", '│', '─', '╭', '╮', '╰', '╯');

    fun next(): PipeStyle = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromId(id: Int): PipeStyle = entries.firstOrNull { it.id == id } ?: HEAVY
    }
}

/**
 * Motor puro de `pipes.sh` (100 % JVM-testeable, sin dependencias Android).
 * Mantiene una rejilla de celdas Unicode con rastro progresivo y autolimpieza suave,
 * y de 1 a 8 tuberías simultáneas en colores neón/clásicos.
 */
class PipesEngine(
    val cols: Int,
    val rows: Int,
    pipeCount: Int = 5,
    initialStyle: PipeStyle = PipeStyle.HEAVY,
    private val rng: Random = Random.Default,
) {
    data class Cell(
        var glyph: Char = ' ',
        var colorIndex: Int = 0,
        var age: Int = 0,
    )

    data class PipeHead(
        var x: Int,
        var y: Int,
        var dir: Int, // 0=UP, 1=RIGHT, 2=DOWN, 3=LEFT
        var colorIndex: Int,
        var stepsSinceTurn: Int = 0,
    )

    val activePipeCount: Int = pipeCount.coerceIn(1, 8)
    var style: PipeStyle = initialStyle
        private set

    val grid: Array<Cell> = Array(cols.coerceAtLeast(4) * rows.coerceAtLeast(4)) { Cell() }
    val safeCols: Int = cols.coerceAtLeast(4)
    val safeRows: Int = rows.coerceAtLeast(4)
    val heads: List<PipeHead> = List(activePipeCount) { idx ->
        PipeHead(
            x = rng.nextInt(safeCols),
            y = rng.nextInt(safeRows),
            dir = rng.nextInt(4),
            colorIndex = idx % PALETTE_SIZE,
        )
    }

    var occupiedCount: Int = 0
        private set

    fun setStyle(newStyle: PipeStyle) {
        if (style == newStyle) return
        val old = style
        style = newStyle
        // Transcodifica los glifos ya dibujados al nuevo estilo al instante.
        for (cell in grid) {
            if (cell.glyph == ' ') continue
            cell.glyph = when (cell.glyph) {
                old.vertical -> newStyle.vertical
                old.horizontal -> newStyle.horizontal
                old.topLeft -> newStyle.topLeft
                old.topRight -> newStyle.topRight
                old.bottomLeft -> newStyle.bottomLeft
                old.bottomRight -> newStyle.bottomRight
                else -> cell.glyph
            }
        }
    }

    fun cycleStyle(): PipeStyle {
        val next = style.next()
        setStyle(next)
        return next
    }

    fun clear() {
        for (cell in grid) {
            cell.glyph = ' '
            cell.age = 0
        }
        occupiedCount = 0
        for (h in heads) {
            h.x = rng.nextInt(safeCols)
            h.y = rng.nextInt(safeRows)
            h.dir = rng.nextInt(4)
            h.colorIndex = rng.nextInt(PALETTE_SIZE)
            h.stepsSinceTurn = 0
        }
    }

    fun step() {
        // Envejece suavemente el rastro y limpia celdas caducadas.
        var count = 0
        for (cell in grid) {
            if (cell.glyph != ' ') {
                cell.age++
                if (cell.age > MAX_TRAIL_AGE) {
                    cell.glyph = ' '
                    cell.age = 0
                } else {
                    count++
                }
            }
        }
        occupiedCount = count

        // Autolimpieza progresiva si la pantalla se satura (> 68 % ocupada).
        if (occupiedCount > (grid.size * 68) / 100) {
            for (cell in grid) {
                if (cell.glyph != ' ' && cell.age > MAX_TRAIL_AGE / 3) {
                    cell.glyph = ' '
                    cell.age = 0
                    occupiedCount--
                }
            }
        }

        for (h in heads) {
            val prevDir = h.dir
            val nextDir = if (h.stepsSinceTurn >= 1 && rng.nextFloat() < TURN_PROBABILITY) {
                if (rng.nextBoolean()) (prevDir + 1) and 3 else (prevDir + 3) and 3
            } else {
                prevDir
            }

            val glyph = glyphFor(prevDir, nextDir, style)
            val idx = h.y * safeCols + h.x
            val cell = grid[idx]
            if (cell.glyph == ' ') occupiedCount++
            cell.glyph = glyph
            cell.colorIndex = h.colorIndex
            cell.age = 0

            h.dir = nextDir
            h.stepsSinceTurn = if (nextDir != prevDir) 0 else h.stepsSinceTurn + 1

            var nx = h.x + DX[nextDir]
            var ny = h.y + DY[nextDir]
            var wrapped = false
            if (nx < 0) { nx = safeCols - 1; wrapped = true }
            else if (nx >= safeCols) { nx = 0; wrapped = true }
            if (ny < 0) { ny = safeRows - 1; wrapped = true }
            else if (ny >= safeRows) { ny = 0; wrapped = true }

            h.x = nx
            h.y = ny
            if (wrapped) {
                h.colorIndex = (h.colorIndex + 1 + rng.nextInt(PALETTE_SIZE - 1)) % PALETTE_SIZE
            }
        }
    }

    companion object {
        const val DIR_UP = 0
        const val DIR_RIGHT = 1
        const val DIR_DOWN = 2
        const val DIR_LEFT = 3

        private val DX = intArrayOf(0, 1, 0, -1)
        private val DY = intArrayOf(-1, 0, 1, 0)
        private const val TURN_PROBABILITY = 0.22f
        const val MAX_TRAIL_AGE = 210
        const val PALETTE_SIZE = 8

        /** Glifo exacto de la celda actual al entrar con [prevDir] y salir con [nextDir]. */
        fun glyphFor(prevDir: Int, nextDir: Int, style: PipeStyle): Char = when (prevDir) {
            DIR_UP -> when (nextDir) {
                DIR_RIGHT -> style.topLeft
                DIR_LEFT -> style.topRight
                else -> style.vertical
            }
            DIR_DOWN -> when (nextDir) {
                DIR_RIGHT -> style.bottomLeft
                DIR_LEFT -> style.bottomRight
                else -> style.vertical
            }
            DIR_RIGHT -> when (nextDir) {
                DIR_UP -> style.bottomRight
                DIR_DOWN -> style.topRight
                else -> style.horizontal
            }
            DIR_LEFT -> when (nextDir) {
                DIR_UP -> style.bottomLeft
                DIR_DOWN -> style.topLeft
                else -> style.horizontal
            }
            else -> style.horizontal
        }
    }
}

private val PIPE_COLORS_ARGB = intArrayOf(
    0xFF00E5FF.toInt(), // cyan neon
    0xFF3DDC84.toInt(), // green terminal
    0xFFFF5CF4.toInt(), // magenta neon
    0xFFFFC400.toInt(), // amber gold
    0xFF539BFF.toInt(), // electric blue
    0xFFFF5252.toInt(), // crimson red
    0xFFB2FF59.toInt(), // acid lime
    0xFFC792EA.toInt(), // soft violet
)

/**
 * Salvapantallas animado estilo `pipes.sh` a 60 fps sobre negro OLED puro.
 * Controles táctiles y teclado: `s` estilo, `c` limpiar, `p` pausa, `q` / Esc / Atrás salir.
 */
@Composable
fun PipesOverlay(
    pipeCount: Int,
    initialStyle: Int,
    fontSizeSp: Float,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val animEnabled = LocalAnimationsEnabled.current
    val focus = remember { FocusRequester() }
    val quitDesc = stringResource(R.string.pipes_exit_desc)

    var engine by remember { mutableStateOf<PipesEngine?>(null) }
    var styleId by remember(initialStyle) { mutableIntStateOf(PipeStyle.fromId(initialStyle).id) }
    var paused by remember { mutableStateOf(false) }
    var frameTick by remember { mutableLongStateOf(0L) }

    DisposableEffect(Unit) {
        keyboard?.hide()
        onDispose { }
    }

    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
    }

    LaunchedEffect(engine, paused, animEnabled) {
        val eng = engine ?: return@LaunchedEffect
        if (!animEnabled) {
            repeat(45) { eng.step() }
            frameTick++
            return@LaunchedEffect
        }
        var lastNs = 0L
        var accumSec = 0f
        val stepPeriodSec = 1f / 26f // ~26 pasos/s a 60 fps fluidos
        while (isActive) {
            withFrameNanos { now ->
                if (lastNs != 0L && !paused) {
                    val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    accumSec += dt
                    var stepped = false
                    while (accumSec >= stepPeriodSec) {
                        eng.step()
                        accumSec -= stepPeriodSec
                        stepped = true
                    }
                    if (stepped) frameTick++
                }
                lastNs = now
            }
        }
    }

    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.LEFT
        }
    }
    val hudStyle = remember {
        TextStyle(
            fontFamily = TermFont,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = Color(0xFF7A8694),
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    e.key == Key.Q || e.key == Key.Escape || (e.isCtrlPressed && e.key == Key.C) -> {
                        onExit(); true
                    }
                    e.key == Key.S -> {
                        engine?.let { styleId = it.cycleStyle().id; frameTick++ }; true
                    }
                    e.key == Key.C -> {
                        engine?.let { it.clear(); frameTick++ }; true
                    }
                    e.key == Key.P || e.key == Key.Spacebar -> {
                        paused = !paused; true
                    }
                    else -> false
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val tick = frameTick
            val cellPx = (fontSizeSp * density * 1.15f).coerceIn(28f, 64f)
            val cols = (size.width / cellPx).toInt().coerceIn(10, 120)
            val rows = ((size.height - 48.dp.toPx()) / cellPx).toInt().coerceIn(10, 160)

            val current = engine
            val eng = if (current == null || current.safeCols != cols || current.safeRows != rows || current.activePipeCount != pipeCount.coerceIn(1, 8)) {
                PipesEngine(
                    cols = cols,
                    rows = rows,
                    pipeCount = pipeCount,
                    initialStyle = PipeStyle.fromId(styleId),
                ).also { engine = it }
            } else {
                current
            }

            paint.textSize = cellPx * 1.04f
            val fm = paint.fontMetrics
            val baselineOffset = (cellPx - (fm.descent - fm.ascent)) / 2f - fm.ascent
            val offsetX = (size.width - cols * cellPx) / 2f

            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                for (r in 0 until eng.safeRows) {
                    val y = r * cellPx + baselineOffset
                    val rowBase = r * eng.safeCols
                    for (c in 0 until eng.safeCols) {
                        val cell = eng.grid[rowBase + c]
                        if (cell.glyph == ' ') continue
                        val baseRgb = PIPE_COLORS_ARGB[cell.colorIndex % PIPE_COLORS_ARGB.size] and 0x00FFFFFF
                        val fade = 1f - (cell.age.toFloat() / PipesEngine.MAX_TRAIL_AGE.toFloat())
                        val alpha = when {
                            cell.age <= 2 -> 255
                            else -> (55 + (fade.coerceIn(0f, 1f) * 195f)).toInt().coerceIn(45, 250)
                        }
                        paint.color = (alpha shl 24) or baseRgb
                        paint.isFakeBoldText = cell.age <= 3
                        native.drawText(cell.glyph.toString(), offsetX + c * cellPx, y, paint)
                    }
                }
            }
            @Suppress("UNUSED_EXPRESSION")
            tick
        }

        // Controles discretos abajo sobre negro OLED
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xB3000000))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "[s] ${PipeStyle.fromId(styleId).label}",
                style = hudStyle,
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clickable(role = Role.Button) {
                        engine?.let { styleId = it.cycleStyle().id; frameTick++ }
                    }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            )
            BasicText(
                text = "[c] clear",
                style = hudStyle,
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clickable(role = Role.Button) {
                        engine?.let { it.clear(); frameTick++ }
                    }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            )
            BasicText(
                text = if (paused) "[p] play" else "[p] pause",
                style = hudStyle.copy(color = if (paused) Color(0xFFFFC400) else Color(0xFF7A8694)),
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clickable(role = Role.Button) { paused = !paused }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            )
            BasicText(
                text = "[q] quit",
                style = hudStyle.copy(color = Color(0xFF3DDC84), fontWeight = FontWeight.Bold),
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clickable(role = Role.Button) { onExit() }
                    .semantics { contentDescription = quitDesc }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            )
        }
    }
}
