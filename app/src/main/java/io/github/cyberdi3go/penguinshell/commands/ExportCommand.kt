/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

class ExportCommand : Command {
    override val name = "export"
    override val summary = "Set a session environment variable"
    override val usage = "export NAME=value"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return EnvCommand().execute(emptyList(), ctx)
        val joined = args.joinToString(" ")
        val eq = joined.indexOf('=')
        if (eq <= 0) return CommandResult.error("Usage: export NAME=value")
        val key = joined.substring(0, eq).trim()
        val value = joined.substring(eq + 1)
        if (!key.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) {
            return CommandResult.error("Invalid variable name.")
        }
        // USER/HOSTNAME también se pueden cambiar por aquí.
        ctx.env[key] = value
        return CommandResult.info("$key=$value")
    }
}
