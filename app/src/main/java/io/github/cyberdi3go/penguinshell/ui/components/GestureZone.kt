/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.components

import io.github.cyberdi3go.penguinshell.data.ConfigSchema

/**
 * la zona de gestos de la salida (pellizco, scroll, toque, historial) debe llenar
 * todo el viewport de la terminal, no el wrap del contenido. En el móvil el pellizco solo
 * funcionaba en la esquina superior izquierda porque `pinchToZoom` estaba en una caja con
 * `weight(1f, fill = false)` que se medía al tamaño de las líneas (a menudo una celda o poco más).
 *
 * El viewport es la pantalla menos los márgenes laterales, el teclado, la fila de teclas extra
 * (si está visible) y el hueco inferior de 48 dp (gesto de inicio). Lo mismo en vertical y
 * horizontal, en la salida normal y en pantalla completa.
 */
object GestureZone {
    data class Rect(val width: Int, val height: Int) {
        fun contains(x: Int, y: Int): Boolean = width > 0 && height > 0 && x in 0 until width && y in 0 until height
        fun center(): Pair<Int, Int> = (width / 2) to (height / 2)
        fun bottomRight(): Pair<Int, Int> = (width - 1).coerceAtLeast(0) to (height - 1).coerceAtLeast(0)
    }

 /** Área que debe ocupar la capa de gestos, en píxeles. */
    fun bounds(
        screenW: Int,
        screenH: Int,
        sidePadding: Int = 0,
        ime: Int = 0,
        extraKeys: Int = 0,
        bottomGap: Int = 0,
    ): Rect {
        val w = (screenW - 2 * sidePadding.coerceAtLeast(0)).coerceAtLeast(0)
        val reserved = ime.coerceAtLeast(0) + extraKeys.coerceAtLeast(0) + bottomGap.coerceAtLeast(0)
 // Si el teclado ya cubre el hueco inferior, no se resta dos veces.
        val overlap = if (ime > 0) bottomGap.coerceAtMost(ime).coerceAtLeast(0) else 0
        val h = (screenH - reserved + overlap).coerceAtLeast(0)
        return Rect(w, h)
    }
}

/**
 * Tamaño de fuente del pellizco (`set font <n>` usa el mismo tope).
 * Extraído para poder probarlo sin Compose.
 */
object FontZoom {
    val MIN = ConfigSchema.MIN_FONT
    val MAX = ConfigSchema.MAX_FONT

    fun apply(current: Float, factor: Float): Float {
        val base = current.coerceIn(MIN, MAX)
        if (!factor.isFinite() || factor <= 0f || factor == 1f) return base
        val next = base * factor
        return if (next.isFinite()) next.coerceIn(MIN, MAX) else base
    }
}

/**
 * Quién se queda un gesto en la zona de salida. Un segundo dedo es siempre pellizco
 * (nunca un toque ni el historial); así el `clickable` de la rejilla no se lo come.
 */
object OutputPointerPolicy {
    enum class Kind { TAP, PINCH, SCROLL, HISTORY, NONE }

    fun decide(
        pointerCount: Int,
        movedBeyondSlop: Boolean,
        released: Boolean,
        inHistoryHalf: Boolean,
        listCanScrollInDirection: Boolean,
    ): Kind = when {
        pointerCount == 2 -> Kind.PINCH
        pointerCount > 2 -> Kind.NONE
        released && !movedBeyondSlop -> Kind.TAP
        !movedBeyondSlop -> Kind.NONE
        inHistoryHalf -> Kind.HISTORY
        listCanScrollInDirection -> Kind.SCROLL
        else -> Kind.HISTORY
    }
}

/**
 * a quién va una pulsación larga de un dedo dentro de la capa de gestos. La salida (por encima
 * del final del contenido) la copia; lo que queda por debajo es la línea de órdenes, que pega por su
 * cuenta; en pantalla completa no hace nada.
 */
object OutputLongPress {
    enum class Target { OUTPUT, LINE, NONE }

    fun target(yPx: Float, outputHeightPx: Float, fullScreen: Boolean): Target = when {
        fullScreen -> Target.NONE
        yPx < outputHeightPx -> Target.OUTPUT
        else -> Target.LINE
    }
}
