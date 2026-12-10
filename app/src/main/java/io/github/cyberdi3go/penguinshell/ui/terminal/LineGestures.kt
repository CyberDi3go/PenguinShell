/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import kotlin.math.abs

/** Lo que pide un gesto sobre la línea de órdenes. La UI lo traduce a [TerminalActions]. */
sealed class LineStep {
    data object Tab : LineStep()
 /** Deslizar ←: borrar toda la línea de órdenes. El nombre se conserva por compatibilidad de tests. */
    data object DeleteWord : LineStep()
    data object HistoryPrev : LineStep()
    data object HistoryNext : LineStep()
 /** Mover el cursor [delta] caracteres (negativo = izquierda). */
    data class Cursor(val delta: Int) : LineStep()
    data object ToggleCtrl : LineStep()
}

/**
 * clasificador puro (sin Compose, probado en JVM) de los gestos de la línea de
 * órdenes, que sustituye a la fila de teclas extra:
 *
 * - Arrastre horizontal que EMPIEZA sobre el texto escrito ([startsOnText]): mueve el cursor un
 * carácter por cada [charWidthPx]. Si al soltar fue un fling rápido a la derecha, se deshace
 * el movimiento y cuenta como Tab.
 * - Deslizamiento horizontal: derecha = Tab, izquierda = borrar toda la línea.
 * - Deslizamiento vertical: arriba = historial anterior, abajo = siguiente (repetible sin soltar).
 * - Mantener pulsado sin moverse ([onHold]): Ctrl fijo para la siguiente tecla.
 */
class LineGestureTracker(
    private val thresholdPx: Float,
    private val charWidthPx: Float,
    private val startsOnText: Boolean,
    private val slopPx: Float = thresholdPx / 4f,
    private val flingVelocityPx: Float = thresholdPx * 25f,
 /** umbral y amortiguación del historial arriba/abajo; null = como antes. */
    private val curve: io.github.cyberdi3go.penguinshell.ui.components.VerticalStepCurve? = null,
) {
    enum class Axis { FREE, CURSOR, HORIZONTAL, VERTICAL, HOLD }

    var axis = Axis.FREE
        private set
    private var dx = 0f
    private var dy = 0f
    private var totalX = 0f
    private var totalY = 0f
    private var cursorAcc = 0f
    private var cursorMoved = 0

 /** El gesto ya es nuestro: la UI consume los eventos para que no lleguen al campo de texto. */
    val claimed: Boolean get() = axis != Axis.FREE

    private var nowMs = 0L

    fun onMove(ddx: Float, ddy: Float, timeMs: Long = 0L): List<LineStep> {
        nowMs = timeMs
        dx += ddx
        dy += ddy
        totalX += ddx
        totalY += ddy
        return when (axis) {
            Axis.FREE -> classify()
            Axis.CURSOR -> cursorSteps(ddx)
            Axis.VERTICAL -> if (curve != null) curveSteps(ddy) else verticalSteps()
            Axis.HORIZONTAL, Axis.HOLD -> emptyList()
        }
    }

    private fun classify(): List<LineStep> {
        val ax = abs(dx)
        val ay = abs(dy)
        if (startsOnText && ax >= slopPx && ax > ay * 1.5f) {
            axis = Axis.CURSOR
            cursorAcc = 0f
            return cursorSteps(dx)
        }
        if (!startsOnText && ax >= thresholdPx && ax > ay * 1.5f) {
            axis = Axis.HORIZONTAL
            return listOf(if (dx > 0) LineStep.Tab else LineStep.DeleteWord)
        }
        if (ay >= (curve?.firstPx ?: thresholdPx) && ay > ax * 1.5f) {
            axis = Axis.VERTICAL
            val step = if (dy < 0) LineStep.HistoryPrev else LineStep.HistoryNext
            curve?.primed(nowMs, if (dy < 0) -1 else 1)
            dx = 0f
            dy = 0f
            return listOf(step)
        }
        return emptyList()
    }

    private fun cursorSteps(ddx: Float): List<LineStep> {
        cursorAcc += ddx
        val n = (cursorAcc / charWidthPx).toInt()
        if (n == 0) return emptyList()
        cursorAcc -= n * charWidthPx
        cursorMoved += n
        return listOf(LineStep.Cursor(n))
    }

    private fun curveSteps(ddy: Float): List<LineStep> = when (curve?.onMove(ddy, nowMs)) {
        -1 -> listOf(LineStep.HistoryPrev)
        1 -> listOf(LineStep.HistoryNext)
        else -> emptyList()
    }

    private fun verticalSteps(): List<LineStep> = when {
        dy <= -thresholdPx -> { dx = 0f; dy = 0f; listOf(LineStep.HistoryPrev) }
        dy >= thresholdPx -> { dx = 0f; dy = 0f; listOf(LineStep.HistoryNext) }
        else -> emptyList()
    }

 /** Pasó el tiempo de pulsación larga: Ctrl fijo, solo si el dedo no se ha movido. */
    fun onHold(): List<LineStep> {
        if (axis != Axis.FREE || abs(totalX) > slopPx || abs(totalY) > slopPx) return emptyList()
        axis = Axis.HOLD
        return listOf(LineStep.ToggleCtrl)
    }

 /**
 * Al soltar, con la velocidad horizontal en px/s. Un fling a la derecha que empezó sobre el
 * texto es Tab: se deshace lo que se movió el cursor.
 */
    fun onUp(velocityX: Float): List<LineStep> {
        val fling = velocityX >= flingVelocityPx && totalX >= thresholdPx && abs(totalX) > abs(totalY) * 1.5f
        if (!fling) return emptyList()
        return when (axis) {
            Axis.CURSOR -> {
                axis = Axis.HORIZONTAL
                val undo = if (cursorMoved != 0) listOf(LineStep.Cursor(-cursorMoved)) else emptyList()
                cursorMoved = 0
                undo + LineStep.Tab
            }
            Axis.FREE -> { axis = Axis.HORIZONTAL; listOf(LineStep.Tab) }
            else -> emptyList()
        }
    }

    companion object {
 /** ¿El punto (x, y), en coordenadas del campo, cae sobre lo escrito? */
        fun isOnText(
            x: Float,
            y: Float,
            textLength: Int,
            textHeightPx: Float,
            lastLineEndPx: Float,
            lineCount: Int,
            charWidthPx: Float,
        ): Boolean {
            if (textLength == 0 || y < 0f || y > textHeightPx || x < 0f) return false
            return lineCount > 1 || x <= lastLineEndPx + charWidthPx
        }
    }
}
