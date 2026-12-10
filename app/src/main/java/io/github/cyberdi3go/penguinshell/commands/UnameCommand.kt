/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import android.os.Build
import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

class UnameCommand : Command {
    override val name = "uname"
    override val summary = "Print system information"
    override val usage = "uname [-a]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val all = args.any { it == "-a" || it == "--all" }
        return if (all) {
            CommandResult.ok(
                "Android ${Build.VERSION.RELEASE} " +
                    "${Build.MANUFACTURER} ${Build.MODEL} " +
                    "API${Build.VERSION.SDK_INT} " +
                    (Build.SUPPORTED_ABIS.firstOrNull() ?: "") +
                    " PenguinShell",
            )
        } else {
            CommandResult.ok("Android")
        }
    }
}
