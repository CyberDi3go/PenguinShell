/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.ManualTexts

class ManCommand : Command {
    override val name = "man"
    override val summary = "Abre el manual de una orden"
    override val usage = "man [orden]"
    override val manual = """
        |man — pantalla del manual
        |
        |Sin nombre: el índice por categorías.
        |Temas: man pipe (filtros de texto), man gestures.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val topic = args.firstOrNull()
        if (topic != null && topic.lowercase() !in ManualTexts.TOPICS && ctx.registry.find(topic) == null) {
            return CommandResult.error("man: no hay manual para '${topic.take(40)}'")
        }
        return CommandResult(
            action = CommandResult.Action.OPEN_MANUAL,
            actionArg = topic,
        )
    }
}
