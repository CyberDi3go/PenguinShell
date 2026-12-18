/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.system.AndroidController

class SettingsCommand : Command {
    override val name = "settings"
    override val summary = "Open app settings or an Android settings panel"
    override val usage = "settings [panel]"
    override val manual = """
        |settings — settings
        |
        |No arguments: open PenguinShell settings.
        |With a panel: open the Android system settings panel.
        |Panels: wifi, bluetooth, display, sound, apps, battery, home,
        |about, date, security, storage, locale, nfc, airplane, appinfo.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) {
            return CommandResult(
                lines = listOf(
                    io.github.cyberdi3go.penguinshell.core.OutputLine(
                        "Opening settings...",
                        io.github.cyberdi3go.penguinshell.core.OutputLine.Kind.INFO,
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
