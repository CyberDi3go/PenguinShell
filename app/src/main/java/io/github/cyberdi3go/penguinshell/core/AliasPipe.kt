/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * 1.2.11: alias cuyo valor lleva una tubería (`alias ag='apps | grep'`; `ag steam`).
 * Devuelve la línea expandida, o null si no hace falta. Lógica pura.
 */
object AliasPipe {
    private val PH = Regex("\\$([1-9@*#])")

    /** Repite mientras el primer tramo sea un alias con tubería (máx. LineParser.MAX_ALIAS_DEPTH, sin bucles). */
    fun expand(line: String, isBuiltin: (String) -> Boolean, resolveAlias: (String) -> String?): String? {
        var cur = line
        var changed = false
        val seen = HashSet<String>()
        repeat(LineParser.MAX_ALIAS_DEPTH) {
            val head = Tokenizer.parse(Pipeline.split(cur).firstOrNull().orEmpty()).tokens.firstOrNull() ?: return if (changed) cur else null
            if (!seen.add(head)) return null
            val next = once(cur, isBuiltin, resolveAlias) ?: return if (changed) cur else null
            cur = next; changed = true
        }
        return if (changed) cur else null
    }

    private fun once(line: String, isBuiltin: (String) -> Boolean, resolveAlias: (String) -> String?): String? {
        val parts = Pipeline.split(line)
        val first = parts.firstOrNull() ?: return null
        val tok = Tokenizer.parse(first)
        if (tok.unclosedQuote || tok.tokens.isEmpty()) return null
        val head = tok.tokens[0]
        if (isBuiltin(head)) return null
        val value = resolveAlias(head) ?: return null
        if (Pipeline.split(value).size < 2) return null
        val args = tok.tokens.drop(1)
        val body = if (PH.containsMatchIn(value)) {
            PH.replace(value) { m ->
                when (val k = m.groupValues[1]) {
                    "@", "*" -> args.joinToString(" ") { quote(it) }
                    "#" -> args.size.toString()
                    else -> args.getOrNull(k.toInt() - 1)?.let { quote(it) }.orEmpty()
                }
            }
        } else (listOf(value) + args.map { quote(it) }).joinToString(" ")
        val out = (listOf(body.trim()) + parts.drop(1)).joinToString(" | ")
        return out.takeIf { it.length <= LineParser.MAX_LINE }
    }

    private fun quote(a: String): String = when {
        a.isEmpty() -> "''"
        a.none { it.isWhitespace() || it in "|'\"\\" } -> a
        '\'' !in a -> "'$a'"
        else -> "\"" + a.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    }
}
