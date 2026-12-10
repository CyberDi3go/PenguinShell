/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.system.AndroidController

class ClipCommand : Command {
    override val name = "clip"
    override val aliases = listOf("clipboard", "pbcopy", "pbpaste", "copy", "paste", "yank")
    override val summary = "Read or write the clipboard"
    override val usage = "clip [get|set <text>]"
    override val manual = """
        |clip — clipboard
        |
        |  clip / clip get     print current clipboard contents
        |  clip set <text>     copy text to clipboard
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty() || args[0] == "get") {
            val t = ctx.android.clipboardGet()
            return if (t.isEmpty()) CommandResult.info("(clipboard empty)")
            else CommandResult.ok(t)
        }
        if (args[0] == "set") {
            if (args.size < 2) return CommandResult.error("Usage: clip set <text>")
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
