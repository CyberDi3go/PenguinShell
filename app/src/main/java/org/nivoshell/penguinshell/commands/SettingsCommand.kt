/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.system.AndroidController

class SettingsCommand : Command {
    override val name = "settings"
    override val summary = "Abre los ajustes de la app o un panel de ajustes de Android"
    override val usage = "settings [panel]"
    override val manual = """
        |settings — ajustes
        |
        |Sin nada detrás: abre los ajustes de Penguin Shell.
        |Con un panel: abre ese panel de ajustes de Android.
        |Paneles: wifi, bluetooth, display, sound, apps, battery, home,
        |about, date, security, storage, locale, nfc, airplane, appinfo.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) {
            return CommandResult(
                lines = listOf(
                    org.nivoshell.penguinshell.core.OutputLine(
                        "Abriendo ajustes...",
                        org.nivoshell.penguinshell.core.OutputLine.Kind.INFO,
                    ),
                ),
                action = CommandResult.Action.OPEN_SETTINGS,
            )
        }
        return when (val r = ctx.android.openSettings(args.first())) {
            is AndroidController.Result.Ok -> CommandResult.info(r.message)
            is AndroidController.Result.Err -> CommandResult.error(r.message)
        }
    }
}
