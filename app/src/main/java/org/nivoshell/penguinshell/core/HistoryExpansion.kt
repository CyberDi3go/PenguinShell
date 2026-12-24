/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * 1.2.9: expansión de historial al principio de la línea, como bash:
 * `!!` última orden, `!n` la número n de `history`, `!-n` la n-ésima desde el final,
 * `!texto` la última que empieza por «texto». Lo que sigue se añade (`!! | grep x`).
 * Lógica pura.
 */
object HistoryExpansion {
    sealed class Result {
        data object None : Result()
        data class Expanded(val line: String) : Result()
        data class Fail(val message: String) : Result()
    }

    private val NUM = Regex("^!(-?)(\\d{1,6})")

 /**
 * `!!` y `!$` valen también en medio de la línea (`sudo !!`, `echo !$`, `cd !$`), como en bash
 * y para las órdenes del launcher. `!$` = última palabra de la orden anterior. No se expanden dentro
 * de comillas simples ni con `\!`. La línea expandida se muestra y solo se ejecuta con Intro.
 */
    fun expand(line: String, history: List<String>): Result {
        val head = expandHead(line, history)
        if (head !is Result.None) return head
        return expandInline(line, history)
    }

    /** `!!`, `!-2` y `!$`: hablan de lo último escrito, sea del launcher o de Debian. `!42` es de bash. */
    private val RECENT = Regex("(^|[\\s|;&(])!([!$]|-\\d)")
    fun isRecent(line: String): Boolean = RECENT.containsMatchIn(line)

 /** Última palabra de [cmd] (sin comillas de cierre sueltas). */
    fun lastWord(cmd: String): String =
        cmd.trimEnd().split(Regex("\\s+")).lastOrNull().orEmpty()

    private fun expandInline(line: String, history: List<String>): Result {
        if ('!' !in line) return Result.None
        val sb = StringBuilder()
        var quoted = false
        var changed = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '\'') quoted = !quoted
            val next = line.getOrNull(i + 1)
            if (!quoted && c == '!' && (next == '!' || next == '$') && (i == 0 || line[i - 1].isWhitespace() || line[i - 1] in "|;&(")) {
                val last = history.lastOrNull() ?: return Result.Fail("!${next}: no está en el historial")
                sb.append(if (next == '!') last else lastWord(last))
                changed = true
                i += 2
                continue
            }
            sb.append(c)
            i++
        }
        if (!changed) return Result.None
        val out = sb.toString().trim()
        if (out.length > LineParser.MAX_LINE) return Result.Fail("la línea es demasiado larga")
        return Result.Expanded(out)
    }

    private fun expandHead(line: String, history: List<String>): Result {
        if (line.length < 2 || line[0] != '!') return Result.None
        val c = line[1]
        if (c.isWhitespace() || c == '=' || c == '(' || c == '$') return Result.None
        val (designator, found) = when {
            c == '!' -> "!!" to history.lastOrNull()
            NUM.containsMatchIn(line) -> {
                val m = NUM.find(line)!!
                val n = m.groupValues[2].toInt()
                val e = if (m.groupValues[1] == "-") history.getOrNull(history.size - n)
                else history.getOrNull(n - 1)
                m.value to e.takeIf { n > 0 }
            }
            else -> {
                val word = line.drop(1).takeWhile { !it.isWhitespace() && it != '|' }
                "!$word" to history.lastOrNull { it.startsWith(word) }
            }
        }
        if (found == null) return Result.Fail("${designator.take(40)}: no está en el historial")
        val rest = line.substring(designator.length)
        val out = (found + rest).trim()
        if (out.length > LineParser.MAX_LINE) return Result.Fail("la línea es demasiado larga")
        return Result.Expanded(out)
    }
}
