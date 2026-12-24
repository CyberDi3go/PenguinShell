/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

class FindOutputCommand : Command {
    override val name = "buscar"
    override val summary = "Busca un texto en lo que hay en pantalla"
    override val usage = "buscar [texto]"
    override val manual = "buscar — busca en la salida de la terminal\n\n" +
        "Abre la barra de búsqueda y resalta cada coincidencia. Las flechas saltan de una a otra.\n" +
        "No distingue mayúsculas. Con teclado físico: Ctrl+Mayús+F."

    override fun execute(args: List<String>, ctx: CommandContext) =
        CommandResult(action = CommandResult.Action.FIND_OUTPUT, actionArg = args.joinToString(" "))
}

class CopyOutputCommand : Command {
    override val name = "copiar"
    override val summary = "Copia la salida de la última orden"
    override val usage = "copiar [número|todo]"
    override val manual = "copiar — copia la salida de una orden al portapapeles\n\n" +
        "Sin nada detrás: la última. Con un número: la de hace tantas órdenes (copiar 2 = la penúltima).\n" +
        "copiar todo: todo lo que hay en pantalla."

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val what = args.firstOrNull()?.lowercase() ?: "1"
        if (args.size > 1 || (what != "todo" && what.toIntOrNull()?.takeIf { it in 1..999 } == null)) return CommandResult.error("Uso: $usage")
        return CommandResult(action = CommandResult.Action.COPY_OUTPUT, actionArg = what)
    }
}
