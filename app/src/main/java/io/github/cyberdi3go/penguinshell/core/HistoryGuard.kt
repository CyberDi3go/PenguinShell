/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * 1.2.11: `config apply` solo se confirma tecleado. Desde el historial (`!!`, `!n`…) se bloquea
 * también dentro de una tubería o detrás de un alias. Lógica pura.
 */
object HistoryGuard {
    fun runsConfigApply(line: String, resolveAlias: (String) -> String? = { null }): Boolean =
        check(line, resolveAlias, 0)

    private fun check(line: String, resolveAlias: (String) -> String?, depth: Int): Boolean {
        if (depth > 4) return true // demasiados alias encadenados: por si acaso, se bloquea
        val t = Tokenizer.parse(line).tokens
        for (i in t.indices) {
            if (t[i].equals("config", true) && t.getOrNull(i + 1)?.equals("apply", true) == true) return true
        }
        // Primer token de cada tramo de la tubería: puede ser un alias.
        val heads = buildList {
            t.firstOrNull()?.let { add(it) }
            t.forEachIndexed { i, s -> if (s == "|") t.getOrNull(i + 1)?.let { add(it) } }
        }
        return heads.any { h -> resolveAlias(h)?.let { check(it, resolveAlias, depth + 1) } == true }
    }
}
