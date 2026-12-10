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
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.random.Random

/** Tipo semántico de cada celda del bonsái ASCII para coloreado fiel. */
enum class BonsaiCellKind {
    EMPTY,
    POT,
    SOIL,
    TRUNK,
    BRANCH,
    LEAF,
    BLOSSOM,
}

/**
 * Motor procedural puro de `cbonsai` (100 % JVM-testeable, sin dependencias Android).
 * Genera la maceta de terracota con musgo y una secuencia ordenada de pasos de crecimiento
 * orgánico (tronco -> ramas -> ramitas -> copa verde multicapa / flores de cerezo `-b`)
 * para poder reproducirse rama a rama (`live`) o completo en un instante.
 */
class BonsaiEngine(
    val cols: Int,
    val rows: Int,
    val blossom: Boolean = false,
    private val rng: Random = Random.Default,
) {
    data class Cell(
        var ch: Char = ' ',
        var kind: BonsaiCellKind = BonsaiCellKind.EMPTY,
        var shade: Int = 0,
    )

    data class GrowthStep(
        val x: Int,
        val y: Int,
        val ch: Char,
        val kind: BonsaiCellKind,
        val shade: Int,
    )

    val safeCols: Int = cols.coerceAtLeast(24)
    val safeRows: Int = rows.coerceAtLeast(16)
    val grid: Array<Cell> = Array(safeCols * safeRows) { Cell() }

    private val steps = ArrayList<GrowthStep>(512)
    var appliedSteps: Int = 0
        private set

    val totalSteps: Int get() = steps.size
    val isFinished: Boolean get() = appliedSteps >= steps.size

    init {
        buildBasePot()
        generateTreeSteps()
    }

    fun applyAll() {
        while (appliedSteps < steps.size) {
            applyNextSteps(64)
        }
    }

    /** Aplica hasta [count] pasos de crecimiento y devuelve true si avanzó al menos uno. */
    fun applyNextSteps(count: Int = 1): Boolean {
        var moved = false
        var n = 0
        while (n < count && appliedSteps < steps.size) {
            val s = steps[appliedSteps++]
            setCell(s.x, s.y, s.ch, s.kind, s.shade)
            moved = true
            n++
        }
        return moved
    }

    fun cellAt(x: Int, y: Int): Cell? {
        if (x !in 0 until safeCols || y !in 0 until safeRows) return null
        return grid[y * safeCols + x]
    }

    private fun setCell(x: Int, y: Int, ch: Char, kind: BonsaiCellKind, shade: Int) {
        if (x !in 0 until safeCols || y !in 0 until safeRows) return
        val c = grid[y * safeCols + x]
        // La maceta no se sobrescribe por hojas caídas.
        if (c.kind == BonsaiCellKind.POT && kind != BonsaiCellKind.POT) return
        c.ch = ch
        c.kind = kind
        c.shade = shade
    }

    private fun emit(x: Int, y: Int, ch: Char, kind: BonsaiCellKind, shade: Int) {
        if (x !in 0 until safeCols || y !in 0 until safeRows) return
        if (y >= safeRows - POT_HEIGHT) return
        steps.add(GrowthStep(x, y, ch, kind, shade))
    }

    private fun buildBasePot() {
        val potWidth = (safeCols - 4).coerceIn(20, 34)
        val left = (safeCols - potWidth) / 2
        val baseTopY = safeRows - POT_HEIGHT

        // Fila 0: borde superior + tierra/musgo
        setCell(left, baseTopY, ':', BonsaiCellKind.POT, 0)
        setCell(left + potWidth - 1, baseTopY, ':', BonsaiCellKind.POT, 0)
        val innerStart = left + 1
        val innerEnd = left + potWidth - 2
        val soilCenter = safeCols / 2
        val soilHalf = (potWidth / 5).coerceAtLeast(3)
        for (x in innerStart..innerEnd) {
            val dist = abs(x - soilCenter)
            if (dist <= soilHalf) {
                val ch = when {
                    dist == soilHalf -> '.'
                    (x + dist) % 3 == 0 -> '~'
                    (x + dist) % 3 == 1 -> '/'
                    else -> '\\'
                }
                setCell(x, baseTopY, ch, BonsaiCellKind.SOIL, dist % 2)
            } else {
                setCell(x, baseTopY, '_', BonsaiCellKind.POT, 1)
            }
        }

        // Fila 1: pared inclinada
        val y1 = baseTopY + 1
        setCell(left + 1, y1, '\\', BonsaiCellKind.POT, 1)
        setCell(left + potWidth - 2, y1, '/', BonsaiCellKind.POT, 1)
        for (x in (left + 2)..(left + potWidth - 3)) {
            if ((x - left) % 5 == 0) setCell(x, y1, '·', BonsaiCellKind.POT, 2)
        }

        // Fila 2: fondo de la maceta
        val y2 = baseTopY + 2
        setCell(left + 2, y2, '\\', BonsaiCellKind.POT, 2)
        setCell(left + potWidth - 3, y2, '/', BonsaiCellKind.POT, 2)
        for (x in (left + 3)..(left + potWidth - 4)) {
            setCell(x, y2, '_', BonsaiCellKind.POT, 2)
        }

        // Fila 3: patitas (_) ... (_)
        val y3 = baseTopY + 3
        val footLeft = left + 3
        val footRight = left + potWidth - 6
        if (footRight > footLeft + 4) {
            writePotText(footLeft, y3, "(_)", 2)
            writePotText(footRight, y3, "(_)", 2)
        }
    }

    private fun writePotText(x: Int, y: Int, text: String, shade: Int) {
        text.forEachIndexed { idx, ch -> setCell(x + idx, y, ch, BonsaiCellKind.POT, shade) }
    }

    private fun generateTreeSteps() {
        val startX = safeCols / 2
        val startY = safeRows - POT_HEIGHT - 1
        val maxHeight = (safeRows - POT_HEIGHT - 3).coerceIn(8, 22)
        val trunkLife = (maxHeight * 0.72f).toInt().coerceIn(7, 16)

        // Raíces visibles sobre el borde del sustrato
        emit(startX - 2, startY, '/', BonsaiCellKind.TRUNK, 0)
        emit(startX - 1, startY, '/', BonsaiCellKind.TRUNK, 1)
        emit(startX, startY, '|', BonsaiCellKind.TRUNK, 0)
        emit(startX + 1, startY, '\\', BonsaiCellKind.TRUNK, 1)
        emit(startX + 2, startY, '\\', BonsaiCellKind.TRUNK, 0)

        growTrunk(startX, startY - 1, life = trunkLife, lean = if (rng.nextBoolean()) 1 else -1)
    }

    private fun growTrunk(startX: Int, startY: Int, life: Int, lean: Int) {
        var x = startX
        var y = startY
        var dirBias = lean
        var remaining = life
        var branchSide = -lean

        while (remaining > 0 && y > 2) {
            val dx = when {
                rng.nextFloat() < 0.42f -> dirBias
                rng.nextFloat() < 0.25f -> -dirBias
                else -> 0
            }
            if (rng.nextFloat() < 0.22f) dirBias = -dirBias

            val nx = (x + dx).coerceIn(4, safeCols - 5)
            val ny = y - 1
            val woodGlyph = woodGlyphFor(nx - x, -1)
            val shade = rng.nextInt(3)

            // Tronco más grueso abajo, estrechándose hacia la copa
            emit(nx, ny, woodGlyph, BonsaiCellKind.TRUNK, shade)
            if (remaining > life / 2) {
                emit(nx - 1, ny, if (dx >= 0) '/' else '|', BonsaiCellKind.TRUNK, (shade + 1) % 3)
                emit(nx + 1, ny, if (dx <= 0) '\\' else '|', BonsaiCellKind.TRUNK, (shade + 2) % 3)
            } else if (remaining > life / 4) {
                emit(nx + if (branchSide > 0) 1 else -1, ny, woodGlyph, BonsaiCellKind.TRUNK, (shade + 1) % 3)
            }

            // Lanza ramas laterales alternando izquierda y derecha
            val progressed = life - remaining
            if (progressed >= 2 && (progressed % 2 == 0 || rng.nextFloat() < 0.45f)) {
                val bLife = (remaining * 0.72f).toInt().coerceIn(4, 10)
                growBranch(nx + branchSide, ny, dirX = branchSide, life = bLife, depth = 0)
                branchSide = -branchSide
            }

            x = nx
            y = ny
            remaining--
        }

        // Corona superior del bonsái
        growBranch(x - 1, y, dirX = -1, life = 5, depth = 1)
        growBranch(x + 1, y, dirX = 1, life = 5, depth = 1)
        emitFoliageCluster(x, (y - 1).coerceAtLeast(1), radiusX = 5, radiusY = 2)
    }

    private fun growBranch(startX: Int, startY: Int, dirX: Int, life: Int, depth: Int) {
        var x = startX
        var y = startY
        var rem = life
        while (rem > 0 && x in 2 until (safeCols - 2) && y in 2 until (safeRows - POT_HEIGHT - 1)) {
            val stepX = if (rng.nextFloat() < 0.75f) dirX else 0
            val stepY = when {
                rng.nextFloat() < 0.55f -> -1
                rng.nextFloat() < 0.15f && depth > 0 -> 1
                else -> 0
            }
            val nx = (x + stepX).coerceIn(2, safeCols - 3)
            val ny = (y + stepY).coerceIn(2, safeRows - POT_HEIGHT - 2)
            val glyph = woodGlyphFor(nx - x, ny - y)
            emit(nx, ny, glyph, BonsaiCellKind.BRANCH, rng.nextInt(3))

            // Subramas en ramas principales
            if (depth == 0 && rem in 2..(life - 2) && rng.nextFloat() < 0.42f) {
                growBranch(nx, ny - 1, dirX = if (rng.nextFloat() < 0.7f) dirX else -dirX, life = (rem - 1).coerceAtLeast(3), depth = 1)
            }

            // Pequeños brotes de follaje cerca del extremo
            if (rem <= 2) {
                emitFoliageCluster(nx, ny, radiusX = 3, radiusY = 1)
            }

            x = nx
            y = ny
            rem--
        }
        emitFoliageCluster(x, y, radiusX = if (depth == 0) 4 else 3, radiusY = 2)
    }

    private fun emitFoliageCluster(cx: Int, cy: Int, radiusX: Int, radiusY: Int) {
        val count = (radiusX * radiusY * 3).coerceIn(8, 28)
        repeat(count) {
            val ox = rng.nextInt(-radiusX, radiusX + 1)
            val oy = rng.nextInt(-radiusY, radiusY + 1)
            // Forma ovalada natural
            val norm = (ox * ox).toFloat() / ((radiusX + 0.5f) * (radiusX + 0.5f)) +
                (oy * oy).toFloat() / ((radiusY + 0.5f) * (radiusY + 0.5f))
            if (norm > 1.05f) return@repeat

            val isOuter = norm > 0.42f
            val isBlossom = blossom && (if (isOuter) rng.nextFloat() < 0.48f else rng.nextFloat() < 0.18f)
            if (isBlossom) {
                val petal = BLOSSOM_CHARS[rng.nextInt(BLOSSOM_CHARS.size)]
                emit(cx + ox, cy + oy, petal, BonsaiCellKind.BLOSSOM, rng.nextInt(3))
            } else {
                val leaf = LEAF_CHARS[rng.nextInt(LEAF_CHARS.size)]
                val shade = if (oy < 0) 3 else rng.nextInt(4)
                emit(cx + ox, cy + oy, leaf, BonsaiCellKind.LEAF, shade)
            }
        }
    }

    private fun woodGlyphFor(dx: Int, dy: Int): Char = when {
        dy == 0 -> if (rng.nextBoolean()) '~' else '_'
        dx > 0 -> '/'
        dx < 0 -> '\\'
        else -> '|'
    }

    companion object {
        const val POT_HEIGHT = 4
        private val LEAF_CHARS = charArrayOf('&', '@', '%', '#', '*', '&', '&')
        private val BLOSSOM_CHARS = charArrayOf('*', '@', '&', '+')
    }
}

private val POT_SHADES = intArrayOf(0xFFE08A5A.toInt(), 0xFFC96F40.toInt(), 0xFFA35028.toInt())
private val SOIL_SHADES = intArrayOf(0xFF4CAF50.toInt(), 0xFF66BB6A.toInt())
private val WOOD_SHADES = intArrayOf(0xFFA1887F.toInt(), 0xFF8D6E63.toInt(), 0xFF6D4C41.toInt())
private val LEAF_SHADES = intArrayOf(0xFF1B5E20.toInt(), 0xFF2E7D32.toInt(), 0xFF4CAF50.toInt(), 0xFF81C784.toInt())
private val BLOSSOM_SHADES = intArrayOf(0xFFEC407A.toInt(), 0xFFF48FB1.toInt(), 0xFFFCE4EC.toInt())

/**
 * Árbol bonsái ASCII procedural estilo `cbonsai` sobre negro OLED puro.
 * - `live`: crecimiento animado rama a rama.
 * - `infinite`: regenera un bonsái nuevo automáticamente al terminar.
 * - `blossom`: modo cerezo en flor (`-b`, pétalos rosas).
 * Tocar pantalla o `r` genera un árbol nuevo; `b` alterna flores; `q` / Esc / Atrás sale.
 */
@Composable
fun BonsaiOverlay(
    live: Boolean,
    infinite: Boolean,
    blossom: Boolean,
    fontSizeSp: Float,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val animEnabled = LocalAnimationsEnabled.current
    val focus = remember { FocusRequester() }
    val quitDesc = stringResource(R.string.bonsai_exit_desc)

    var blossomMode by remember(blossom) { mutableStateOf(blossom) }
    var generation by remember { mutableIntStateOf(0) }
    var gridCols by remember { mutableIntStateOf(0) }
    var gridRows by remember { mutableIntStateOf(0) }
    var engine by remember { mutableStateOf<BonsaiEngine?>(null) }
    var frameTick by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        keyboard?.hide()
        onDispose { }
    }

    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
    }

    LaunchedEffect(gridCols, gridRows, blossomMode, generation, live, infinite, animEnabled) {
        if (gridCols <= 0 || gridRows <= 0) return@LaunchedEffect
        while (isActive) {
            val eng = BonsaiEngine(cols = gridCols, rows = gridRows, blossom = blossomMode)
            engine = eng
            frameTick++
            if (live && animEnabled) {
                while (isActive && !eng.isFinished) {
                    eng.applyNextSteps(2)
                    frameTick++
                    delay(30L)
                }
            } else {
                eng.applyAll()
                frameTick++
            }
            if (!infinite) break
            delay(2600L)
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
                    e.key == Key.R || e.key == Key.Spacebar -> {
                        generation++; true
                    }
                    e.key == Key.B -> {
                        blossomMode = !blossomMode
                        generation++
                        true
                    }
                    else -> false
                }
            },
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { generation++ })
                },
        ) {
            val tick = frameTick
            val charH = (fontSizeSp * density * 1.18f).coerceIn(26f, 54f)
            val charW = charH * 0.62f
            val cols = ((size.width - 16.dp.toPx()) / charW).toInt().coerceIn(28, 72)
            val rows = ((size.height - 64.dp.toPx()) / charH).toInt().coerceIn(18, 42)
            if (cols != gridCols || rows != gridRows) {
                gridCols = cols
                gridRows = rows
            }

            val eng = engine ?: return@Canvas
            paint.textSize = charH * 0.94f
            val fm = paint.fontMetrics
            val baselineOffset = (charH - (fm.descent - fm.ascent)) / 2f - fm.ascent
            val offsetX = (size.width - eng.safeCols * charW) / 2f
            val offsetY = ((size.height - 48.dp.toPx()) - eng.safeRows * charH) / 2f

            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                for (r in 0 until eng.safeRows) {
                    val y = offsetY + r * charH + baselineOffset
                    val rowBase = r * eng.safeCols
                    for (c in 0 until eng.safeCols) {
                        val cell = eng.grid[rowBase + c]
                        if (cell.kind == BonsaiCellKind.EMPTY || cell.ch == ' ') continue
                        paint.color = when (cell.kind) {
                            BonsaiCellKind.POT -> POT_SHADES[cell.shade % POT_SHADES.size]
                            BonsaiCellKind.SOIL -> SOIL_SHADES[cell.shade % SOIL_SHADES.size]
                            BonsaiCellKind.TRUNK -> WOOD_SHADES[cell.shade % WOOD_SHADES.size]
                            BonsaiCellKind.BRANCH -> WOOD_SHADES[(cell.shade + 1) % WOOD_SHADES.size]
                            BonsaiCellKind.LEAF -> LEAF_SHADES[cell.shade % LEAF_SHADES.size]
                            BonsaiCellKind.BLOSSOM -> BLOSSOM_SHADES[cell.shade % BLOSSOM_SHADES.size]
                            BonsaiCellKind.EMPTY -> 0
                        }
                        paint.isFakeBoldText = cell.kind == BonsaiCellKind.TRUNK || cell.kind == BonsaiCellKind.BLOSSOM
                        native.drawText(cell.ch.toString(), offsetX + c * charW, y, paint)
                    }
                }
            }
            @Suppress("UNUSED_EXPRESSION")
            tick
        }

        // Controles discretos abajo
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xB3000000))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "[tap/r] new",
                style = hudStyle,
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clickable(role = Role.Button) { generation++ }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            )
            BasicText(
                text = if (blossomMode) "[b] sakura" else "[b] green",
                style = hudStyle.copy(color = if (blossomMode) Color(0xFFF48FB1) else Color(0xFF66BB6A)),
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clickable(role = Role.Button) {
                        blossomMode = !blossomMode
                        generation++
                    }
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
