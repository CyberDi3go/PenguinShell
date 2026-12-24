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
    override val summary = "Abre ajustes, apps, favoritas y el buscador de órdenes"
    override val usage = "palette"
    override val manual = """
        |palette — paleta de órdenes
        |
        |Uso
        |  palette
        |
        |Es lo mismo que mantener dos dedos en la pantalla.
        |Busca apps, ajustes u órdenes. En Atajos están el historial y Copiar línea.
        |La orden se escribe para que la revises. Solo Intro la ejecuta.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult(action = CommandResult.Action.OPEN_PALETTE)
}
