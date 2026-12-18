/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

class DeviceCommand : Command {
    override val name = "device"
    override val aliases = listOf("info")
    override val summary = "Compact device summary"
    override val usage = "device"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val lines = ArrayList<String>()
        lines += "${ctx.env["USER"]}@${ctx.env["HOSTNAME"]}"
        lines += "------------------------"
        lines += ctx.android.deviceInfo()
        lines += ctx.android.batteryInfo()
        lines += "Default launcher: " + if (ctx.android.isDefaultHome()) "yes (this app)" else "no"
        return CommandResult.ok(*lines.toTypedArray())
    }
}
