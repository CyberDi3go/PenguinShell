/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandDocs
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.TextLayout
import org.nivoshell.penguinshell.core.GestureHelp

class HelpCommand : Command {
    override val name = "help"
    override val aliases = listOf("?")
    override val summary = "Lista las órdenes disponibles"
    override val usage = "help [orden]"
    override val manual = """
        |help — ayuda de las órdenes
        |
        |Sin nada detrás: lista todas las órdenes con un resumen corto.
        |Con un nombre: enseña cómo se usa esa orden.
        |help gestures (o help gestos): los gestos y sus órdenes equivalentes.
        |help start: primeros pasos (lo mismo que sale la primera vez).
        |Para el manual completo: man <orden>
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val topic = args.firstOrNull()?.lowercase()
        if (topic == "gestures" || topic == "gestos") {
            return CommandResult.ok(*GestureHelp.lines().toTypedArray())
        }
 // primeros pasos (la misma guía del primer arranque, recuperable cuando se quiera).
        if (topic == "start" || topic == "inicio") {
            return CommandResult.ok(*GestureHelp.start().toTypedArray())
        }
        if (topic == "licenses" || topic == "licence" || topic == "license" || topic == "legal") {
            return CommandResult.ok(*LicensesCommand.TEXT.lines().toTypedArray())
        }
        if (args.isNotEmpty()) {
            val cmd = ctx.registry.find(args[0])
                ?: return CommandResult.error("help: no existe la orden '${args[0].take(40)}'")
            val out = arrayListOf("Uso: ${cmd.usage}", cmd.summary)
            CommandDocs.EXAMPLES[cmd.name]?.firstOrNull()?.let { out += "Ejemplo: ${it.first}" }
            out += "Manual: man ${cmd.name}"
            return CommandResult.ok(*out.toTypedArray())
        }
        val lines = ArrayList<String>()
        val c = ctx.columns
        lines += TextLayout.wrap("Órdenes. 'help <orden>' cómo se usa · 'man <orden>' manual · 'help start' primeros pasos · 'help gestures' gestos · 'palette' menú · 'man pipe' filtros." + REAL, c)
        lines += ""
        val nameW = ctx.registry.all().maxOfOrNull { it.name.length }?.coerceIn(6, 14) ?: 12
 // 1.2.14: agrupado por categorías; lo que no tenga categoría va al final («Other»).
        for ((title, cmds) in CommandDocs.grouped(ctx.registry.all())) {
            lines += "$title:"
            for (cmd in cmds) {
                val aliases = ctx.registry.aliasesOf(cmd)
                val alias = if (aliases.isEmpty()) "" else " (${aliases.joinToString()})"
                lines += TextLayout.row(cmd.name, cmd.summary + alias, nameW, c)
            }
            lines += ""
        }
        if (lines.lastOrNull() == "") lines.removeAt(lines.size - 1)
        lines += ""
        lines += TextLayout.wrap("Salir: exit | home | android, o tres dedos quietos. Ajustes: settings.", c)
        return CommandResult.ok(*lines.toTypedArray())
    }

    private companion object {
        /** En la edición con Debian, todo lo que no esté en esta lista es un programa de Linux. */
        val REAL = if (org.nivoshell.penguinshell.core.RealLinux.ACTIVE)
            " Aquí solo están las órdenes del launcher y del móvil: todo lo demás (ls, htop, ssh, git…) es Debian de verdad, y si un programa no está, te propone instalarlo."
        else ""
    }
}
