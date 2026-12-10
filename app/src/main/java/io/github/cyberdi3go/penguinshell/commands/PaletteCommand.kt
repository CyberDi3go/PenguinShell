/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

/** `palette`: abre la paleta (lo mismo que mantener pulsado el fondo). */
class PaletteCommand : Command {
    override val name = "palette"
    override val aliases = listOf("menu")
    override val summary = "Open command palette: settings, favorites, history search"
    override val usage = "palette"
    override val manual = """
        |palette — command palette
        |
        |Usage
        |  palette
        |
        |Same as holding two fingers on the screen.
        |Shows Copy line and favorites at the top, followed by settings and history search.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult(action = CommandResult.Action.OPEN_PALETTE)
}
