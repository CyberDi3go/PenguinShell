/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * Parseo de una línea de la terminal (comillas y expansión de alias).
 * Lógica pura, sin Android: así se puede probar en JVM.
 */
object LineParser {
    const val MAX_ALIAS_DEPTH = 5
    const val MAX_LINE = 8192
    /** 1.2.12: tope de la expansión de alias (`x = a $@ $@ $@…` no puede agotar memoria). */
    const val MAX_TOKENS = 1000
    const val MAX_EXPANDED_CHARS = 2 * MAX_LINE

    sealed class Result {
        data class Ok(val name: String, val args: List<String>) : Result()
        data class Fail(val message: String) : Result()
        data object Empty : Result()
    }

    /**
     * @param isBuiltin true si el token es un comando interno (no se expande como alias).
     * @param resolveAlias devuelve el cuerpo del alias o null si no existe.
     */
    fun parse(
        line: String,
        isBuiltin: (String) -> Boolean,
        resolveAlias: (String) -> String?,
    ): Result {
        if (line.length > MAX_LINE) return Result.Fail("la línea es demasiado larga")
        val tokenized = Tokenizer.parse(line)
        if (tokenized.unclosedQuote) return Result.Fail("comillas sin cerrar")
        var tokens = tokenized.tokens
        if (tokens.isEmpty()) return Result.Empty

        val seen = LinkedHashSet<String>()
        var depth = 0
        while (depth < MAX_ALIAS_DEPTH) {
            val head = tokens[0]
            if (isBuiltin(head)) break
            val body = resolveAlias(head) ?: break
            if (!seen.add(head)) return Result.Fail("$head: el alias se llama a sí mismo")
            if (body.isBlank()) return Result.Fail("$head: alias vacío")
            val expanded = Tokenizer.parse(body)
            if (expanded.unclosedQuote) return Result.Fail("$head: comillas sin cerrar en el alias")
            tokens = withArgsOrNull(expanded.tokens, tokens.drop(1))
                ?: return Result.Fail("$head: el alias ampliado es demasiado largo")
            if (tokens.isEmpty()) return Result.Fail("$head: alias vacío")
            depth++
        }
        if (tokens.isEmpty()) return Result.Empty
        val head = tokens[0]
        if (depth >= MAX_ALIAS_DEPTH && !isBuiltin(head) && resolveAlias(head) != null) {
            return Result.Fail("$head: la cadena de alias es demasiado larga")
        }
        return Result.Ok(head, tokens.drop(1))
    }

    private val PLACEHOLDER = Regex("\\$([1-9]|@|\\*|#)")

    /**
     * 1.2.9: alias con argumentos. Si el cuerpo usa $1..$9, $@/$* o $#, se sustituyen
     * (un token que es solo «$@» se convierte en todos los argumentos); si no, se añaden al final.
     * Un $n sin argumento desaparece.
     */
    fun withArgs(body: List<String>, args: List<String>): List<String> =
        withArgsOrNull(body, args) ?: emptyList()

    /** Igual que [withArgs], pero null si el resultado pasa de [MAX_TOKENS] o [MAX_EXPANDED_CHARS]. */
    fun withArgsOrNull(body: List<String>, args: List<String>): List<String>? {
        val argChars = args.sumOf { it.length + 1 }
        if (body.none { PLACEHOLDER.containsMatchIn(it) }) {
            val r = body + args
            return r.takeIf { it.size <= MAX_TOKENS && body.sumOf { t -> t.length + 1 } + argChars <= MAX_EXPANDED_CHARS }
        }
        val out = ArrayList<String>()
        var chars = 0
        for (t in body) {
            if (out.size > MAX_TOKENS || chars > MAX_EXPANDED_CHARS) return null
            // Estimación antes de construir: cada $@/$* puede meter todos los argumentos.
            val ph = PLACEHOLDER.findAll(t).count()
            if (chars + t.length + ph.toLong() * argChars > MAX_EXPANDED_CHARS) return null
            if (t == "$@" || t == "$*") { out += args; chars += argChars; continue }
            val r = PLACEHOLDER.replace(t) { m ->
                when (val k = m.groupValues[1]) {
                    "@", "*" -> args.joinToString(" ")
                    "#" -> args.size.toString()
                    else -> args.getOrNull(k.toInt() - 1).orEmpty()
                }
            }
            if (r.isNotEmpty() || t.isEmpty()) { out += r; chars += r.length + 1 }
        }
        return out.takeIf { it.size <= MAX_TOKENS && chars <= MAX_EXPANDED_CHARS }
    }
}
