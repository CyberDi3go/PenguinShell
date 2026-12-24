/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * 1.3.0: variables como bash: `$NAME`, `${NAME}` y `$?` (código de la última orden).
 * Entre comillas simples o con `\$` no se expande; `$1`, `$@` se dejan (son de los alias).
 * Una variable que no existe queda vacía. Lógica pura.
 */
object VarExpansion {
    private const val MAX_OUT = LineParser.MAX_EXPANDED_CHARS

    sealed class Result {
        data class Ok(val line: String) : Result()
        data class Fail(val message: String) : Result()
    }

    fun expand(line: String, lookup: (String) -> String?): Result {
        if (!line.contains('$')) return Result.Ok(line)
        val out = StringBuilder()
        var inSingle = false
        var inDouble = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\\' && !inSingle && i + 1 < line.length -> { out.append(c).append(line[i + 1]); i += 2; continue }
                c == '\'' && !inDouble -> inSingle = !inSingle
                c == '"' && !inSingle -> inDouble = !inDouble
                c == '$' && !inSingle -> {
                    val n = line.getOrNull(i + 1)
                    when {
                        n == '?' -> { out.append(lookup("?") ?: "0"); i += 2; continue }
                        n == '{' -> {
                            val end = line.indexOf('}', i + 2)
                            if (end < 0) return Result.Fail("sustitución incorrecta")
                            val name = line.substring(i + 2, end)
                            if (!isName(name) && name != "?") return Result.Fail("\${$name}: sustitución incorrecta")
                            out.append(lookup(name).orEmpty()); i = end + 1
                            if (out.length > MAX_OUT) return Result.Fail("la línea es demasiado larga")
                            continue
                        }
                        n != null && (n == '_' || n.isLetter()) && n.code < 128 -> {
                            var j = i + 1
                            while (j < line.length && (line[j] == '_' || (line[j].isLetterOrDigit() && line[j].code < 128))) j++
                            out.append(lookup(line.substring(i + 1, j)).orEmpty()); i = j
                            if (out.length > MAX_OUT) return Result.Fail("la línea es demasiado larga")
                            continue
                        }
                    }
                }
            }
            out.append(c)
            i++
        }
        return Result.Ok(out.toString())
    }

    private fun isName(s: String) =
        s.isNotEmpty() && (s[0] == '_' || s[0].isLetter()) && s.all { it == '_' || (it.isLetterOrDigit() && it.code < 128) }
}
