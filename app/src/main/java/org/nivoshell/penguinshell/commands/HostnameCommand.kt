/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

class HostnameCommand : Command {
    override val name = "hostname"
    override val summary = "Muestra o cambia el nombre de equipo del prompt"
    override val usage = "hostname [nombre]"
    override val manual = """
        |hostname — nombre de equipo del prompt
        |
        |Sin nada detrás: muestra el nombre actual.
        |Con un nombre: lo cambia y lo guarda (igual que 'set host <nombre>').
        |Solo cambia el prompt de la terminal, no el nombre de Android.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.ok(ctx.settings?.settings?.value?.host ?: ctx.env["HOSTNAME"] ?: "android")
 // el mismo camino que `set hostname` (RFC 1123, ajustes, rootfs y prompt).
        return org.nivoshell.penguinshell.core.LinuxLauncherHooks.hostname(args.take(1), ctx.settings, ctx.env)
    }
}
