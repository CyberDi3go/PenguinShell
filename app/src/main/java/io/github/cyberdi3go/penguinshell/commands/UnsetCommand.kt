/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

class UnsetCommand : Command {
    override val name = "unset"
    override val summary = "Remove a session environment variable"
    override val usage = "unset NAME"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.error("Usage: unset NAME")
        val key = args[0]
        if (key in setOf("USER", "HOSTNAME", "HOME", "SHELL", "TERM")) {
            return CommandResult.error("Cannot unset $key (reserved variable).")
        }
        ctx.env.remove(key)
        return CommandResult.info("unset $key")
    }
}
