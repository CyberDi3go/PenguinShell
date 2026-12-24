/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * 1.2.14: errores uniformes estilo bash (`cmd: error`) y «did you mean» para órdenes mal
 * escritas. Lógica pura.
 */
object ErrorStyle {
    /** Ya tiene forma «algo: …» o «algo sub: …» (p. ej. «config import: …»). */
    private val PREFIXED = Regex("^[A-Za-z0-9_.?=-]{1,24}( [a-z-]{1,12})?: ")
    /** Palabras que no se pasan a minúscula al ir tras «cmd: ». */
    private val PROPER = setOf("Android", "Linux", "Debian", "Wi-Fi", "Bluetooth", "NFC", "Google", "HOME", "UTC", "ISO", "QR", "URL")

    fun format(cmd: String, text: String): String {
        val name = cmd.lowercase().take(24)
        val first = text.substringBefore('\n')
        val rest = if (text.contains('\n')) "\n" + text.substringAfter('\n') else ""
        val head = when {
            first.startsWith("Uso: ") -> "$name: uso: ${first.removePrefix("Uso: ")}"
            first.startsWith("uso: ") -> "$name: $first"
            PREFIXED.containsMatchIn(first) -> first
            else -> "$name: ${lowerFirst(first)}"
        }
        return trimDot(head) + rest
    }

    /** Aplica [format] a la primera línea de error de un resultado; el resto queda igual. */
    fun normalize(cmd: String, r: CommandResult): CommandResult {
        val i = r.lines.indexOfFirst { it.kind == OutputLine.Kind.STDERR }
        if (i < 0) return r
        val lines = r.lines.toMutableList()
        lines[i] = lines[i].copy(text = format(cmd, lines[i].text))
        return r.copy(lines = lines)
    }

    private fun lowerFirst(s: String): String {
        if (s.length < 2 || !s[0].isUpperCase() || !s[1].isLowerCase()) return s
        val word = s.substringBefore(' ')
        if (word.trimEnd('.', ',', ':', ';') in PROPER) return s
        return s[0].lowercaseChar() + s.substring(1)
    }

    /** Sin punto final (como bash), salvo puntos suspensivos. */
    private fun trimDot(s: String): String = if (s.endsWith(".") && !s.endsWith("..")) s.dropLast(1) else s

    // ------------------------------------------------------------ «did you mean»

    /** La orden o alias más parecida, si está cerca (1 cambio hasta 4 letras, 2 a partir de 5). */
    fun didYouMean(typed: String, names: Collection<String>): String? {
        val t = typed.lowercase()
        if (t.length < 2 || t.length > 32) return null
        val max = if (t.length <= 4) 1 else 2
        return names.asSequence()
            .map { it.lowercase() }
            .filter { it != t && kotlin.math.abs(it.length - t.length) <= max }
            .map { it to distance(t, it) }
            .filter { it.second <= max }
            .sortedWith(compareBy<Pair<String, Int>>({ it.second }, { it.first.length }, { it.first }))
            .firstOrNull()?.first
    }

    /** Distancia de edición con transposición de letras vecinas (Damerau, versión OSA). */
    internal fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            var v = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, d[i - 2][j - 2] + 1)
            d[i][j] = v
        }
        return d[a.length][b.length]
    }
}
