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

class BrowseCommand : Command {
    override val name = "browse"
    override val aliases = listOf("xdg-open", "url")
    override val summary = "Abre una dirección en el navegador"
    override val usage = "browse <url>"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.error("Uso: browse <url>")
        return when (val r = ctx.android.openUrl(args[0])) {
            is AndroidController.Result.Ok -> CommandResult.info(r.message)
            is AndroidController.Result.Err -> CommandResult.error(r.message)
        }
    }
}
