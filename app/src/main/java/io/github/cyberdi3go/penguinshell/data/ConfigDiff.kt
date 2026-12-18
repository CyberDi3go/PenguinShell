/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.data

import io.github.cyberdi3go.penguinshell.api.TerminalSettings

/** Qué cambiaría al aplicar una configuración. Lógica pura, para enseñarlo antes de pedir Intro. */
object ConfigDiff {
    data class Plan(
        val target: TerminalSettings,
        /** Alias que se crean o cambian. */
        val aliases: Map<String, String>,
        /** Una línea por cambio, como `header: off → on`. */
        val lines: List<String>,
        /** 1.2.11: grupos que se crean o sustituyen (lista vacía = borrar). */
        val tags: Map<String, List<String>> = emptyMap(),
    ) {
        val isEmpty: Boolean get() = lines.isEmpty()
    }

    fun plan(
        current: TerminalSettings,
        currentAliases: Map<String, String>,
        parsed: ConfigParser.Parsed,
        currentTags: Map<String, List<String>> = emptyMap(),
    ): Plan {
        val base = plan(current, parsed.applyTo(current), currentAliases, parsed.aliases)
        val changed = LinkedHashMap<String, List<String>>()
        val extra = ArrayList<String>()
        for ((g, l) in parsed.tags) {
            val old = currentTags[g]
            if (old == l) continue
            changed[g] = l
            extra += "tag $g: ${if (old == null) "(new)" else "${old.size} app(s)"} → ${l.size} app(s)"
        }
        return base.copy(lines = base.lines + extra, tags = changed)
    }

    fun plan(
        current: TerminalSettings,
        target: TerminalSettings,
        currentAliases: Map<String, String> = emptyMap(),
        newAliases: Map<String, String> = emptyMap(),
    ): Plan {
        val lines = ArrayList<String>()
        for (k in ConfigSchema.KEYS) {
            val a = k.get(current)
            val b = k.get(target)
            if (a != b) lines += "${k.name}: $a → $b"
        }
        if (current.favorites != target.favorites) {
            lines += "fav: ${fmt(current.favorites)} → ${fmt(target.favorites)}"
        }
        val changed = LinkedHashMap<String, String>()
        for ((k, v) in newAliases) {
            val old = currentAliases[k]
            if (old == v) continue
            changed[k] = v
            lines += if (old == null) "alias $k: (new) → $v" else "alias $k: $old → $v"
        }
        return Plan(target, changed, lines)
    }

    private fun fmt(l: List<String>) = if (l.isEmpty()) "(none)" else l.joinToString(", ", "[", "]")
}
