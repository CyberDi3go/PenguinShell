/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

class UnsetCommand : Command {
    override val name = "unset"
    override val summary = "Borra una variable de la sesión"
    override val usage = "unset NOMBRE"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.error("Uso: unset NOMBRE")
        val key = args[0]
        if (key in setOf("USER", "HOSTNAME", "HOME", "SHELL", "TERM")) {
            return CommandResult.error("No se puede borrar $key (variable reservada).")
        }
        ctx.env.remove(key)
        return CommandResult.info("unset $key")
    }
}
