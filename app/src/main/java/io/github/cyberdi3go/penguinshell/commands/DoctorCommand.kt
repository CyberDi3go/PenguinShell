/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

class DoctorCommand : Command {
    override val name = "doctor"
    override val summary = "Quick app and environment diagnostics"
    override val usage = "doctor"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val lines = ArrayList<String>()
        lines += "PenguinShell — doctor"
        lines += "---------------------------"
        lines += "Mode: native Android commands and customization (offline)"
        lines += io.github.cyberdi3go.penguinshell.core.StartupTrace.line()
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
