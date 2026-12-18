/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.system.AndroidController

class ShareCommand : Command {
    override val name = "share"
    override val summary = "Share text via the system share sheet"
    override val usage = "share <text>"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val text = args.joinToString(" ").trim()
        if (text.isEmpty()) return CommandResult.error("Usage: share <text>")
        return when (val r = ctx.android.shareText(text)) {
            is AndroidController.Result.Ok -> CommandResult.info(r.message)
            is AndroidController.Result.Err -> CommandResult.error(r.message)
        }
    }
}
