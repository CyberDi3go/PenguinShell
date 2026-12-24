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

class DefaultHomeCommand : Command {
    override val name = "setdefault"
    override val aliases = listOf("set-home", "sethome")
    override val summary = "Pide ser el launcher predeterminado (o abre el selector)"
    override val usage = "setdefault"
    override val manual = """
        |setdefault — usa esta app como launcher predeterminado
        |
        |En Android 10 o posterior abre la petición de pantalla de inicio.
        |Si ya lo es, lo dice. Para cambiar a otro, escribe: home
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (ctx.android.isDefaultHome()) {
            return CommandResult.info("Ya es el launcher predeterminado.")
        }
        return when (val r = ctx.android.openDefaultHomeRole()) {
            is AndroidController.Result.Ok -> CommandResult.info(r.message)
            is AndroidController.Result.Err -> CommandResult.error(r.message)
        }
    }
}
