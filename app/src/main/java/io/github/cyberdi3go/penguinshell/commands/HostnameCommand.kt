/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

class HostnameCommand : Command {
    override val name = "hostname"
    override val summary = "Show or change the prompt hostname"
    override val usage = "hostname [name]"
    override val manual = """
        |hostname — prompt hostname
        |
        |No arguments: print the current hostname.
        |With a name: change and save it (same as 'set host <name>').
        |Only affects the terminal prompt, not Android's actual system hostname.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.ok(ctx.settings?.settings?.value?.host ?: ctx.env["HOSTNAME"] ?: "android")
 // el mismo camino que `set hostname` (RFC 1123, ajustes, rootfs y prompt).
        return io.github.cyberdi3go.penguinshell.core.LinuxLauncherHooks.hostname(args.take(1), ctx.settings, ctx.env)
    }
}
