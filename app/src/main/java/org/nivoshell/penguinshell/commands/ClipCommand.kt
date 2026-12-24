/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.system.AndroidController

class ClipCommand : Command {
    override val name = "clip"
    override val aliases = listOf("clipboard", "pbcopy", "pbpaste", "copy", "paste", "yank")
    override val summary = "Lee o escribe el portapapeles"
    override val usage = "clip [get|set <texto>]"
    override val manual = """
        |clip — portapapeles
        |
        |  clip / clip get     muestra lo que hay en el portapapeles
        |  clip set <texto>    copia un texto
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty() || args[0] == "get") {
            val t = ctx.android.clipboardGet()
            return if (t.isEmpty()) CommandResult.info("(portapapeles vacío)")
            else CommandResult.ok(t)
        }
        if (args[0] == "set") {
            if (args.size < 2) return CommandResult.error("Uso: clip set <texto>")
            val text = args.drop(1).joinToString(" ")
            return when (val r = ctx.android.clipboardSet(text)) {
                is AndroidController.Result.Ok -> CommandResult.info(r.message)
                is AndroidController.Result.Err -> CommandResult.error(r.message)
            }
        }
        // Sin subcomando: tratar todo como set.
        return when (val r = ctx.android.clipboardSet(args.joinToString(" "))) {
            is AndroidController.Result.Ok -> CommandResult.info(r.message)
            is AndroidController.Result.Err -> CommandResult.error(r.message)
        }
    }
}
