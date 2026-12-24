/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/** Registro de comandos por nombre y alias. */
class CommandRegistry {
    private val byName = LinkedHashMap<String, Command>()
    private val primary = LinkedHashMap<String, Command>()

    fun register(command: Command) {
        val key = command.name.lowercase()
        require(key.isNotBlank()) { "Orden sin nombre" }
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

    /**
     * Quita un nombre. Si es el principal de una orden, desaparece la orden entera; si es un alias,
     * solo ese alias.
     */
    fun remove(name: String) {
        val key = name.lowercase()
        val cmd = primary.remove(key)
        if (cmd != null) byName.values.removeAll { it === cmd } else byName.remove(key)
    }

    /** Otros nombres con los que se puede llamar a [cmd] en este registro. */
    fun aliasesOf(cmd: Command): List<String> =
        byName.entries.filter { it.value === cmd && it.key != cmd.name.lowercase() }.map { it.key }

 /** Comandos únicos, sin repetir por alias, ordenados por nombre. */
    fun all(): List<Command> = primary.values.sortedBy { it.name }

 /** Todos los nombres invocables (para el autocompletado). */
    fun names(): Set<String> = byName.keys
}
