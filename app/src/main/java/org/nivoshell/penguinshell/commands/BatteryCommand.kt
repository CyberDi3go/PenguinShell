/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

class BatteryCommand : Command {
    override val name = "battery"
    override val summary = "Muestra el estado de la batería"
    override val usage = "battery"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult.ok(ctx.android.batteryInfo())
}
