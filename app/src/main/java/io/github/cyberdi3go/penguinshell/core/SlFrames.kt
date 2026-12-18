/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * 1.2.9: fotogramas del `sl` animado (lógica pura; la UI solo los pinta a pantalla completa).
 * El tren entra por la derecha y sale por la izquierda; humo y ruedas alternan.
 */
object SlFrames {
    private val SMOKE = listOf(
        listOf("   (  )  (@@)  ( )", "  (@@@)    (  )   "),
        listOf("  (@@)  ( )  (@@@)", "   (  )   (@@)    "),
    )
    private val BODY = listOf(
        "      ====        ________",
        "  _D _|  |_______/        \\__I_I",
        "   |(_)---  |   H\\________/ |  |",
        "   /     |  |   H  |  |     |  |",
        "  |      |  |   H  |__--------|",
        "  |_______|_|___H__/__|_____/[]",
    )
    private val WHEELS = listOf(
        "   \\_/   \\_O=====O=====O=====O/",
        "   \\_/   \\_/O=====O=====O=====O",
    )

    val WIDTH: Int = (SMOKE.flatten() + BODY + WHEELS).maxOf { it.length }
    val HEIGHT: Int = 2 + BODY.size + 1

    /** Pasos hasta que el tren sale del todo (una columna por paso). */
    fun steps(columns: Int): Int = maxOf(1, columns) + WIDTH

    /** Fotograma [step] para [columns] columnas: HEIGHT líneas, ninguna más ancha que columns. */
    fun frame(columns: Int, step: Int): List<String> {
        val cols = maxOf(1, columns)
        val x = cols - step // columna donde empieza el tren (puede ser negativa)
        val sprite = SMOKE[(step / 4) % 2] + BODY + WHEELS[(step / 2) % 2]
        return sprite.map { row -> place(row, x, cols) }
    }

    private fun place(row: String, x: Int, cols: Int): String {
        val sb = StringBuilder()
        for (c in 0 until cols) {
            val i = c - x
            sb.append(if (i in row.indices) row[i] else ' ')
        }
        return sb.toString().trimEnd()
    }
}
