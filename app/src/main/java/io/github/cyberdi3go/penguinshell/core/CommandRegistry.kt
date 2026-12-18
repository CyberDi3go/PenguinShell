/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/** Registro de comandos por nombre y alias. */
class CommandRegistry {
    private val byName = LinkedHashMap<String, Command>()
    private val primary = LinkedHashMap<String, Command>()

    fun register(command: Command) {
        val key = command.name.lowercase()
        require(key.isNotBlank()) { "Unnamed command" }
        primary[key] = command
        byName[key] = command
        command.aliases.forEach { byName[it.lowercase()] = command }
    }

    fun find(name: String): Command? = byName[name.lowercase()]

 /** alias extra (p. ej. `fastfetch-android`) sin tocar el comando. */
    fun addAlias(alias: String, canonical: String) {
        val cmd = primary[canonical.lowercase()] ?: return
        val key = alias.lowercase()
        if (key.isNotBlank() && key !in byName) byName[key] = cmd
    }

 /** Comandos únicos, sin repetir por alias, ordenados por nombre. */
    fun all(): List<Command> = primary.values.sortedBy { it.name }

 /** Todos los nombres invocables (para el autocompletado). */
    fun names(): Set<String> = byName.keys
}
