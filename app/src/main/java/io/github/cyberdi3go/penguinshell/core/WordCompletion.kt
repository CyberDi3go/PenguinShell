/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.Completion

/**
 * -d (§24.9): parte pura de [io.github.cyberdi3go.penguinshell.api.LinuxProvider.complete].
 *
 * [target] lee la palabra que acaba en el cursor (barras invertidas, comillas simples y dobles CERRADAS) y
 * devuelve su valor literal, que es lo único que se manda a bash (en base64, como dato: nunca se evalúa).
 * No se completa (null) cuando la palabra puede significar otra cosa: `$`, comilla invertida, `*`, `?`, `[`,
 * paréntesis o llaves sin escapar, una comilla sin cerrar, controles o más de [MAX_WORD] caracteres.
 * [build] ordena, escapa como bash y calcula el prefijo común de los nombres que devolvió bash.
 */
object WordCompletion {
    const val MAX_WORD = 1024
 /** Marca de «hay más» que añade bash cuando pasa de [Completion.MAX] nombres. */
    const val TRUNCATED = "\u0001"

    data class Target(val start: Int, val end: Int, val literal: String, val kind: Completion.Kind)

    fun target(line: String, cursor: Int): Target? {
        val end = cursor.coerceIn(0, line.length)
        if (end > LineParser.MAX_LINE) return null
        var start = 0
        var cmdPos = true
        val lit = StringBuilder()
        var i = 0
        var hasWord = false
        var wordStartCmd = true
        fun beginWord(at: Int) { if (!hasWord) { hasWord = true; start = at; wordStartCmd = cmdPos } }
        while (i < end) {
            val c = line[i]
            when {
                c == ' ' || c == '\t' -> { if (hasWord) { cmdPos = false; hasWord = false; lit.setLength(0) }; i++ }
                c == ';' || c == '|' || c == '&' -> { hasWord = false; lit.setLength(0); cmdPos = true; i++ }
                c == '<' || c == '>' -> { hasWord = false; lit.setLength(0); cmdPos = false; i++ }
                c == '\\' -> {
                    if (i + 1 >= end) return null
                    beginWord(i); lit.append(line[i + 1]); i += 2
                }
                c == '\'' -> {
                    beginWord(i)
                    val close = line.indexOf('\'', i + 1)
                    if (close < 0 || close >= end) return null
                    lit.append(line, i + 1, close); i = close + 1
                }
                c == '"' -> {
                    beginWord(i)
                    var j = i + 1
                    var closed = false
                    while (j < end) {
                        val d = line[j]
                        if (d == '"') { closed = true; break }
                        if (d == '$' || d == '`') return null
                        if (d == '\\' && j + 1 < end && line[j + 1] in "\"\\$`") { lit.append(line[j + 1]); j += 2; continue }
                        lit.append(d); j++
                    }
                    if (!closed) return null
                    i = j + 1
                }
                c == '$' || c == '`' || c == '*' || c == '?' || c == '[' || c == '(' || c == ')' || c == '{' || c == '}' || c == '!' -> return null
                c < ' ' || c == '\u007f' -> return null
                else -> { beginWord(i); lit.append(c); i++ }
            }
        }
        if (!hasWord) { start = end; lit.setLength(0); wordStartCmd = cmdPos }
        val word = lit.toString()
        if (word.length > MAX_WORD || word.any { it < ' ' || it == '\u007f' }) return null
        return Target(start, end, word, if (wordStartCmd) Completion.Kind.COMMAND else Completion.Kind.PATH)
    }

    private const val META = " \t!\"#$&'()*;<>?[\\]^`{|}"

 /** Escapado como bash. En rutas con `~` al principio (`~/`, `~usuario/`) el `~/` tecleado se conserva. */
    fun escape(s: String, keepTilde: Boolean): String {
        if (s.any { it < ' ' || it == '\u007f' || it in '\u0080'..'\u009f' }) return TabCompletion.escape(s)
        var head = ""
        var rest = s
        if (keepTilde && s.startsWith("~")) {
            val slash = s.indexOf('/')
            val user = if (slash < 0) s.substring(1) else s.substring(1, slash)
            if (user.all { it.isLetterOrDigit() || it == '_' || it == '.' || it == '-' }) {
                head = if (slash < 0) s else s.substring(0, slash + 1)
                rest = if (slash < 0) "" else s.substring(slash + 1)
            }
        }
        val sb = StringBuilder(head)
        for ((k, c) in rest.withIndex()) {
            if (c in META || (k == 0 && head.isEmpty() && c == '~')) sb.append('\\')
            sb.append(c)
        }
        return sb.toString()
    }

 /** [names] = lo que devolvió bash (no confiable; con la marca [TRUNCATED] si había más). */
    fun build(t: Target, names: List<String>): Completion {
        val truncated = names.any { it == TRUNCATED }
        val clean = names.asSequence().filter { it != TRUNCATED && it.isNotEmpty() && it.length <= MarkFilter.MAX_CANDIDATE_LEN }
            .filter { it.startsWith(t.literal) }
            .distinct().sorted().take(Completion.MAX).toList()
        val keepTilde = t.kind == Completion.Kind.PATH && t.literal.startsWith("~")
        val esc = clean.map { escape(it, keepTilde) }
        val common = if (clean.isEmpty()) "" else escape(TabCompletion.commonPrefix(clean), keepTilde)
        val one = clean.size == 1
        return Completion(t.start, t.end, t.literal, t.kind, esc, common, one, one && clean[0].endsWith("/"), truncated)
    }
}
