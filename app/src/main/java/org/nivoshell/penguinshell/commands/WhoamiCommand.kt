/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

class WhoamiCommand : Command {
    override val name = "whoami"
    override val summary = "Muestra el usuario del prompt"
    override val usage = "whoami"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult.ok(ctx.env["USER"] ?: "user")
}
