/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

class EchoCommand : Command {
    override val name = "echo"
    override val summary = "Print text"
    override val usage = "echo [text...]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult.ok(args.joinToString(" "))
}
