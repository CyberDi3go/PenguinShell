/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.TabRules

/**
 * `tab` para help/man/autocompletado. La orden la atiende la pantalla (TerminalViewModel) antes de
 * llegar aquí; si llega por otro camino, solo explica el uso.
 */
class TabCommand : Command {
    override val name = "tab"
    override val summary = "Más terminales de Debian (pestañas)"
    override val usage = TabRules.USAGE
    override val manual = """
        tab new        abre otra terminal de Debian (hasta ${TabRules.MAX})
        tab list       lista las pestañas abiertas (también 'tab' a secas)
        tab <n>        va a la pestaña n (la 1 es esta terminal)
        tab next       va a la siguiente
        tab close [n]  cierra la pestaña n (por defecto, la actual)

        Cada pestaña tiene su shell, su texto y su historial (~/.bash_history_tab<n>).
        Toca + / n/N / × a la derecha de la fila de teclas.
        Con otras pestañas abiertas, 'linux install/reset/remove' e importar una copia esperan.
    """.trimIndent()

 /** Sin Linux (o si llega por otro camino que la pantalla), solo explica por qué no hay pestañas. */
    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult.error(org.nivoshell.penguinshell.api.NoLinuxProvider.tabUnavailableReason() ?: "uso: ${TabRules.USAGE}")
}
