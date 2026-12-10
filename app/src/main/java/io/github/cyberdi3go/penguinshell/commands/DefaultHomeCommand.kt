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

class DefaultHomeCommand : Command {
    override val name = "setdefault"
    override val aliases = listOf("set-home", "sethome")
    override val summary = "Request default home launcher role (or open chooser)"
    override val usage = "setdefault"
    override val manual = """
        |setdefault — set this app as the default launcher
        |
        |On Android 10+, opens the HOME role request dialog.
        |If already default, reports it. To switch away, run: home
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (ctx.android.isDefaultHome()) {
            return CommandResult.info("Already set as the default launcher.")
        }
        return when (val r = ctx.android.openDefaultHomeRole()) {
            is AndroidController.Result.Ok -> CommandResult.info(r.message)
            is AndroidController.Result.Err -> CommandResult.error(r.message)
        }
    }
}
