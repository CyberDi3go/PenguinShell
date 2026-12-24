/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import android.os.Build
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

class UnameCommand : Command {
    override val name = "uname"
    override val summary = "Muestra la información del sistema"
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
