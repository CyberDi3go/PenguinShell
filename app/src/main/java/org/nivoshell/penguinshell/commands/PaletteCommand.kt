/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

/** `palette`: abre la paleta (lo mismo que mantener pulsado el fondo). */
class PaletteCommand : Command {
    override val name = "palette"
    override val aliases = listOf("menu")
    override val summary = "Open settings, apps, favorites and the command finder"
    override val usage = "palette"
    override val manual = """
        |palette — command palette
        |
        |Usage
        |  palette
        |
        |Same as holding two fingers on the screen.
        |Find apps, settings or commands. Use Atajos for history and Copy line.
        |A command is inserted for review. Only Enter runs it.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult(action = CommandResult.Action.OPEN_PALETTE)
}
