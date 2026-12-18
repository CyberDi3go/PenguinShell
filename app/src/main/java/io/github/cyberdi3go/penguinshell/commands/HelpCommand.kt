/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandDocs
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.core.TextLayout
import io.github.cyberdi3go.penguinshell.core.GestureHelp
import io.github.cyberdi3go.penguinshell.core.LineRouter

class HelpCommand : Command {
    override val name = "help"
    override val aliases = listOf("?")
    override val summary = "List available commands"
    override val usage = "help [command]"
    override val manual = """
        |help — command reference
        |
        |No arguments: list all commands with a short summary.
        |With a name: show usage and summary for that command.
        |help gestures (or help gestos): list gestures and their equivalent commands.
        |help start: first steps (the same hint shown on first launch).
        |For the full manual, run: man <command>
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
                ?: return CommandResult.error("help: no such command '${args[0].take(40)}'")
            val out = arrayListOf("Usage: ${cmd.usage}", cmd.summary)
            CommandDocs.EXAMPLES[cmd.name]?.firstOrNull()?.let { out += "Example: ${it.first}" }
            out += "Manual: man ${cmd.name}"
            return CommandResult.ok(*out.toTypedArray())
        }
        val lines = ArrayList<String>()
        val c = ctx.columns
        lines += TextLayout.wrap("Commands. 'help <command>' usage · 'man <command>' manual · 'help start' first steps · 'help gestures' gestures · 'palette' menu · 'man pipe' filters. With Linux installed, commands that also exist in Linux run there; use <cmd>-android for the built-in (e.g. fastfetch-android).", c)
        lines += ""
        val nameW = ctx.registry.all().maxOfOrNull { it.name.length }?.coerceIn(6, 14) ?: 12
 // 1.2.14: agrupado por categorías; lo que no tenga categoría va al final («Other»).
        for ((title, cmds) in CommandDocs.grouped(ctx.registry.all())) {
            lines += "$title:"
            for (cmd in cmds) {
                val aliases = LineRouter.displayAliases(cmd.name, cmd.aliases)
                val alias = if (aliases.isEmpty()) "" else " (${aliases.joinToString()})"
                lines += TextLayout.row(cmd.name, cmd.summary + alias, nameW, c)
            }
            lines += ""
        }
        if (lines.lastOrNull() == "") lines.removeAt(lines.size - 1)
        lines += ""
        lines += TextLayout.wrap("Exit: exit | home | android, or 3-finger hold. Settings: settings.", c)
        return CommandResult.ok(*lines.toTypedArray())
    }
}
