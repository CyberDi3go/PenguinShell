/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/** La salida de la terminal vista por órdenes: qué líneas ha escrito cada una y dónde está un texto. */
object OutputBlocks {
    /** Órdenes que hablan de la salida de otra: no cuentan como «la última». */
    private val ABOUT_OUTPUT = Regex("(copiar|buscar)(\\s.*)?")

    /** Líneas que escribió la orden a la que pertenece [index] (sin la propia orden), o vacío. */
    fun around(size: Int, index: Int, isCommand: (Int) -> Boolean): IntRange {
        if (index !in 0 until size) return IntRange.EMPTY
        var from = index
        while (from >= 0 && !isCommand(from)) from--
        var to = if (isCommand(index)) index + 1 else index
        while (to < size && !isCommand(to)) to++
        return (from + 1) until to
    }

    /** Salida de la [n]-ésima orden contando desde el final (1 = la última que escribió algo). */
    fun last(size: Int, n: Int, isCommand: (Int) -> Boolean, text: (Int) -> String): IntRange {
        var end = size
        var left = n
        for (i in size - 1 downTo 0) {
            if (!isCommand(i)) continue
            val r = (i + 1) until end
            if (!r.isEmpty() && !ABOUT_OUTPUT.matches(text(i).trim()) && --left == 0) return r
            end = i
        }
        return if (left == 1 && end > 0) 0 until end else IntRange.EMPTY
    }

    /** Posiciones de [query] en [line], sin distinguir mayúsculas. */
    fun find(line: String, query: String): List<IntRange> {
        if (query.isEmpty()) return emptyList()
        val out = ArrayList<IntRange>()
        var at = line.indexOf(query, 0, ignoreCase = true)
        while (at >= 0 && out.size < 200) {
            out += at until at + query.length
            at = line.indexOf(query, at + query.length, ignoreCase = true)
        }
        return out
    }

    /** «12 s», «3 min 5 s», «1 h 2 min». null si ha sido tan breve que no aporta nada. */
    fun duration(ms: Long): String? {
        val s = ms / 1000
        return when {
            s < LONG_SECONDS -> null
            s < 60 -> "$s s"
            s < 3600 -> "${s / 60} min" + if (s % 60 > 0) " ${s % 60} s" else ""
            else -> "${s / 3600} h" + if (s % 3600 >= 60) " ${s % 3600 / 60} min" else ""
        }
    }

    const val LONG_SECONDS = 10
}
