/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

class ExportCommand : Command {
    override val name = "export"
    override val summary = "Define una variable de la sesión"
    override val usage = "export NOMBRE=valor"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return EnvCommand().execute(emptyList(), ctx)
        val joined = args.joinToString(" ")
        val eq = joined.indexOf('=')
        if (eq <= 0) return CommandResult.error("Uso: export NOMBRE=valor")
        val key = joined.substring(0, eq).trim()
        val value = joined.substring(eq + 1)
        if (!key.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) {
            return CommandResult.error("Nombre de variable no válido.")
        }
        // USER/HOSTNAME también se pueden cambiar por aquí.
        ctx.env[key] = value
        return CommandResult.info("$key=$value")
    }
}
