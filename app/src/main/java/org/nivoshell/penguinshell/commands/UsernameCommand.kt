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
    override val summary = "Show or change the prompt username"
    override val usage = "username <name>"
    override val manual = """
        |username — prompt username
        |
        |Changes and saves USER for the prompt (user@android). Same as 'set user <name>'.
        |Does not create system users. 1-32 chars of [A-Za-z0-9._-], cannot start with '-' or '.'.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.ok(ctx.env["USER"] ?: "user")
        val name = args[0].trim()
        org.nivoshell.penguinshell.core.NameRules.reject(name)?.let {
            return CommandResult.error("username: invalid name: $it")
        }
        ctx.env["USER"] = name
        return CommandResult.info("User = $name")
    }
}
