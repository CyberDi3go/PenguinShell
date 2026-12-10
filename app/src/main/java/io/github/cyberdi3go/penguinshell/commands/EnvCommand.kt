/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

class EnvCommand : Command {
    override val name = "env"
    override val aliases = listOf("printenv")
    override val summary = "Show session environment variables"
    override val usage = "env"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val lines = ctx.env.entries.sortedBy { it.key }.map { "${it.key}=${it.value}" }
        return CommandResult.ok(*lines.toTypedArray())
    }
}
