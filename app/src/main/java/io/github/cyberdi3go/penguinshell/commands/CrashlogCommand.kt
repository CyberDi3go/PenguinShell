/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.core.CrashLog

/** muestra el último fallo registrado (solo lectura); `crashlog clear` lo borra. */
class CrashlogCommand : Command {
    override val name = "crashlog"
    override val summary = "Show the last recorded crash (local only)"
    override val usage = "crashlog [clear]"
    override val manual = """
        |crashlog        print the last recorded crash or abnormal Linux exit
        |crashlog clear  delete the local crash log
        |Stored only in the app's private storage. Never sent anywhere.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult = when {
        args.isEmpty() -> CrashLog.last()?.let { CommandResult.ok(*it.lines().toTypedArray()) }
            ?: CommandResult.info("No crashes recorded.")
        args.size == 1 && args[0] == "clear" ->
            if (CrashLog.clear() || CrashLog.read() == null) CommandResult.info("Crash log cleared.")
            else CommandResult.error("crashlog: could not delete the log")
        else -> CommandResult.error("crashlog: usage: $usage")
    }
}
