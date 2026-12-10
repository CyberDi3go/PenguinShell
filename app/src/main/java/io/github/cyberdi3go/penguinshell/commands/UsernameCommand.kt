/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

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
        io.github.cyberdi3go.penguinshell.core.NameRules.reject(name)?.let {
            return CommandResult.error("username: invalid name: $it")
        }
        ctx.env["USER"] = name
        return CommandResult.info("User = $name")
    }
}
