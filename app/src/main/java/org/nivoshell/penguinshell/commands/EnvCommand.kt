/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

class EnvCommand : Command {
    override val name = "env"
    override val aliases = listOf("printenv")
    override val summary = "Muestra las variables de la sesión"
    override val usage = "env"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val lines = ctx.env.entries.sortedBy { it.key }.map { "${it.key}=${it.value}" }
        return CommandResult.ok(*lines.toTypedArray())
    }
}
