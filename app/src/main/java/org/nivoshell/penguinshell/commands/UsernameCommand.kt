/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

class UsernameCommand : Command {
    override val name = "username"
    override val aliases = listOf("user")
    override val summary = "Muestra o cambia el usuario del prompt"
    override val usage = "username <nombre>"
    override val manual = """
        |username — usuario del prompt
        |
        |Cambia y guarda USER para el prompt (user@android). Igual que 'set user <nombre>'.
        |No crea usuarios del sistema. 1-32 caracteres de [A-Za-z0-9._-], sin empezar por '-' ni '.'.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.ok(ctx.env["USER"] ?: "user")
        val name = args[0].trim()
        org.nivoshell.penguinshell.core.NameRules.reject(name)?.let {
            return CommandResult.error("username: nombre no válido: $it")
        }
        ctx.env["USER"] = name
        return CommandResult.info("Usuario = $name")
    }
}
