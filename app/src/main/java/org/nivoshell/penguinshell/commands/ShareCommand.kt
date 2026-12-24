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

class ShareCommand : Command {
    override val name = "share"
    override val summary = "Comparte un texto con el menú del sistema"
    override val usage = "share <texto>"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val text = args.joinToString(" ").trim()
        if (text.isEmpty()) return CommandResult.error("Uso: share <texto>")
        return when (val r = ctx.android.shareText(text)) {
            is AndroidController.Result.Ok -> CommandResult.info(r.message)
            is AndroidController.Result.Err -> CommandResult.error(r.message)
        }
    }
}
