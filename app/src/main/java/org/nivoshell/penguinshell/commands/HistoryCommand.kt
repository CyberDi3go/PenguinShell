/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

class HistoryCommand : Command {
    override val name = "history"
    override val summary = "Muestra o borra el historial de órdenes"
    override val usage = "history [n|clear|-c]"
    override val manual = """
        |history — órdenes escritas antes
        |
        |  history          todas (numeradas)
        |  history 20       las 20 últimas
        |  history clear    borra todo lo guardado: historial del launcher, predictor de Linux
        |                   y la sesión guardada (texto y carpeta). También: history -c
        |  history | grep open   busca en él
        |  !!               repite la última orden (también vale !! | grep x)
        |  !12              ejecuta la orden número 12
        |  !-2              la penúltima
        |  !open            la última que empieza por 'open'
        |Una orden repetida se guarda una sola vez. Nunca se guardan: una línea que empieza por un espacio,
        |una línea vacía ni lo escrito con el eco apagado (contraseñas).
        |El historial está solo en la carpeta privada de la app (fuera de las copias), con un máximo de 1000
        |entradas (se van las más antiguas).
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.size == 1 && (args[0] == "clear" || args[0] == "-c")) {
            // Normalmente lo atiende CommandEngine (también borra lo registrado en HistoryClear).
            ctx.store.clearHistory()
            val failed = org.nivoshell.penguinshell.core.HistoryClear.clearAll()
            return if (failed.isEmpty()) CommandResult.info("Historial borrado (launcher, predictor de Linux y sesión guardada).")
            else CommandResult.error("history: no se pudo borrar todo (${failed.joinToString()})")
        }
        val n = args.firstOrNull()?.toIntOrNull()
        val items = if (n != null && n > 0) ctx.history.takeLast(n) else ctx.history
        if (items.isEmpty()) return CommandResult.info("(historial vacío)")
        val start = ctx.history.size - items.size + 1
        val lines = items.mapIndexed { i, line -> "  ${start + i}  $line" }
        return CommandResult.ok(*lines.toTypedArray())
    }
}
