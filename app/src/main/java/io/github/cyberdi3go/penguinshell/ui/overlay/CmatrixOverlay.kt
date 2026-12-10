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
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import io.github.cyberdi3go.penguinshell.R
import io.github.cyberdi3go.penguinshell.ui.LocalAnimationsEnabled
import kotlinx.coroutines.isActive
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.random.Random

/**
 * Estado puro de la lluvia Matrix: columnas independientes con velocidad, cola y glifos.
 * Sin dependencias de Android para poder probarlo en JVM.
 */
internal class CmatrixEngine(
    val columns: Int,
    val rows: Int,
    private val rng: Random = Random.Default,
) {
    class Column(
        var headY: Float,
        var speed: Float,
        var trailLen: Int,
        val chars: CharArray,
    )

    val drops: Array<Column> = Array(columns.coerceAtLeast(1)) {
        val r = rows.coerceAtLeast(1)
        Column(
            headY = rng.nextFloat() * (r + 12) - 10f,
            speed = MIN_SPEED + rng.nextFloat() * (MAX_SPEED - MIN_SPEED),
            trailLen = MIN_TRAIL + rng.nextInt(MAX_TRAIL - MIN_TRAIL + 1),
            chars = CharArray(r) { randomGlyph() },
        )
    }

    private fun randomGlyph(): Char = CHARSET[rng.nextInt(CHARSET.length)]

    fun step(dtSeconds: Float) {
        val dt = dtSeconds.coerceIn(0f, 0.05f)
        val r = rows.coerceAtLeast(1)
        for (col in drops) {
            val prevRow = floor(col.headY).toInt()
            col.headY += col.speed * dt
            val newRow = floor(col.headY).toInt()
            if (newRow != prevRow && newRow in 0 until r) {
                col.chars[newRow] = randomGlyph()
            }
            // Mutación discreta en la estela para dar el brillo característico.
            if (rng.nextFloat() < MUTATE_CHANCE) {
                val idx = rng.nextInt(r)
                col.chars[idx] = randomGlyph()
            }
            if (col.headY - col.trailLen > r + 2f) {
                col.headY = -(1f + rng.nextFloat() * 12f)
                col.speed = MIN_SPEED + rng.nextFloat() * (MAX_SPEED - MIN_SPEED)
                col.trailLen = MIN_TRAIL + rng.nextInt(MAX_TRAIL - MIN_TRAIL + 1)
            }
        }
    }

    companion object {
        private const val MIN_SPEED = 7f
        private const val MAX_SPEED = 20f
        private const val MIN_TRAIL = 8
        private const val MAX_TRAIL = 24
        private const val MUTATE_CHANCE = 0.08f

        /** Katakana de ancho medio + dígitos + símbolos ASCII clásicos de `cmatrix`. */
        const val CHARSET =
            "ｦｧｨｩｪｫｬｭｮｯｰｱｲｳｴｵｶｷｸｹｺｻｼｽｾｿﾀﾁﾂﾃﾄﾅﾆﾇﾈﾉﾊﾋﾌﾍﾎﾏﾐﾑﾒﾓﾔﾕﾖﾗﾘﾙﾚﾛﾜﾝ" +
                "0123456789@#$%&*+=:<>/\\|{}[]"
    }
}

private class EngineHolder(var engine: CmatrixEngine? = null)

/**
 * Overlay a pantalla completa de `cmatrix`: lluvia verde estilo Matrix en Compose Canvas.
 * Sale al pulsar `q`, Escape, Ctrl+C, botón Atrás o tocar la pantalla.
 * La corrutina de animación se cancela automáticamente al desmontarse el composable.
 */
@Composable
fun CmatrixOverlay(
    fontSizeSp: Float,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val exitDesc = stringResource(R.string.cmatrix_exit_desc)

    val density = LocalDensity.current
    // Más fino: glifos algo más pequeños que el texto de la terminal → más columnas.
    val glyphSp = (fontSizeSp * 0.85f).coerceIn(10f, 15f)
    val glyphPx = with(density) { glyphSp.sp.toPx() }

    val headPaint = remember(glyphPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = glyphPx
            color = android.graphics.Color.rgb(228, 255, 228)
        }
    }
    val trailPaint = remember(glyphPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = glyphPx
        }
    }

    val cellW = remember(headPaint) { headPaint.measureText("W").coerceAtLeast(10f) * 1.08f }
    val cellH = remember(headPaint) {
        val fm = headPaint.fontMetrics
        ((fm.descent - fm.ascent) * 1.05f).coerceAtLeast(12f)
    }
    val baselineOffset = remember(headPaint) { -headPaint.fontMetrics.ascent }

    val holder = remember { EngineHolder() }
    var frameTick by remember { mutableIntStateOf(0) }

    val animEnabled = LocalAnimationsEnabled.current
    ExitOnPause(onExit)

    LaunchedEffect(Unit) {
        keyboard?.hide()
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(animEnabled) {
        if (!animEnabled) {
            // Sin animaciones: un único fotograma fijo, sin bucle.
            while (holder.engine == null) withFrameNanos { }
            repeat(60) { holder.engine?.step(0.05f) }
            frameTick++
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = (now - lastNanos) / 1_000_000_000f
                    holder.engine?.step(dt)
                }
                lastNanos = now
                frameTick++
            }
        }
    }

    val charBuf = remember { CharArray(1) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    e.key == Key.Q || e.key == Key.Escape -> { onExit(); true }
                    e.isCtrlPressed && e.key == Key.C -> { onExit(); true }
                    else -> { onExit(); true }
                }
            }
            .exitOnAnyPointer(onExit)
            .semantics {
                role = Role.Button
                contentDescription = exitDesc
                onClick(label = exitDesc) { onExit(); true }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cols = floor(size.width / cellW).toInt().coerceAtLeast(1)
            val rows = ceil(size.height / cellH).toInt().coerceAtLeast(1)
            val cur = holder.engine
            val active = if (cur == null || cur.columns != cols || cur.rows != rows) {
                CmatrixEngine(cols, rows).also { holder.engine = it }
            } else {
                cur
            }
            // Fuerza el redibujo en cada frame sincronizado.
            if (frameTick < 0) return@Canvas

            val native = drawContext.canvas.nativeCanvas
            val drops = active.drops
            for (c in drops.indices) {
                val col = drops[c]
                val headRow = floor(col.headY).toInt()
                val tailRow = headRow - col.trailLen
                val startRow = tailRow.coerceAtLeast(0)
                val endRow = headRow.coerceAtMost(rows - 1)
                if (endRow < startRow) continue
                val x = c * cellW
                for (r in startRow..endRow) {
                    charBuf[0] = col.chars[r]
                    val y = r * cellH + baselineOffset
                    val dist = headRow - r
                    if (dist == 0) {
                        headPaint.alpha = (150 + (col.headY - headRow) * 105f).toInt().coerceIn(150, 255)
                        native.drawText(charBuf, 0, 1, x, y, headPaint)
                    } else {
                        val frac = (1f - dist.toFloat() / col.trailLen.toFloat()).coerceIn(0.05f, 1f)
                        val green = (40 + (frac * frac * 215f).toInt()).coerceIn(40, 255)
                        val red = if (dist <= 2) (40 * frac).toInt() else 0
                        val blue = if (dist <= 2) (60 * frac).toInt() else 0
                        val alpha = (frac * 255f).toInt().coerceIn(20, 255)
                        trailPaint.color = android.graphics.Color.argb(alpha, red, green, blue)
                        native.drawText(charBuf, 0, 1, x, y, trailPaint)
                    }
                }
            }
        }
    }
}
