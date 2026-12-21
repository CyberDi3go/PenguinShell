/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.BuildConfig
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

class DoctorCommand : Command {
    override val name = "doctor"
    override val summary = "Quick app and environment diagnostics"
    override val usage = "doctor"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val lines = ArrayList<String>()
        lines += "Penguin Shell ${BuildConfig.VERSION_NAME} — doctor"
        lines += "-".repeat(lines.first().length)
        lines += "Mode: native Android commands and customization (offline)"
        lines += org.nivoshell.penguinshell.core.StartupTrace.line()
        lines += "Registered commands: ${ctx.registry.all().size}"
        lines += "History (session): ${ctx.history.size}"
        lines += "Default launcher: " + if (ctx.android.isDefaultHome()) "yes" else "no"
        lines += ctx.android.batteryInfo()
        lines += "Local data: ${ctx.store.notes().size} notes, ${ctx.store.todos().size} todos, ${ctx.store.aliases().size} aliases, ${ctx.settings?.settings?.value?.favorites?.size ?: 0} favorites"
        lines += "Emergency exit: home | exit | android → launcher chooser"
        lines += "OK"
        return CommandResult.ok(*lines.toTypedArray())
    }
}
