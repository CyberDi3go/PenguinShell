/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.system.AndroidController

class OpenCommand : Command {
    override val name = "open"
    override val aliases = listOf("launch", "app")
    override val summary = "Abre una app por su nombre o paquete"
    override val usage = "open <app|paquete>"
    override val manual = """
        |open — abre una app instalada
        |
        |Busca por el nombre visible o por el paquete.
        |Si coinciden varias, las lista para que afines.
        |Ejemplos:
        |  open Chrome
        |  open com.android.settings
        |
        |Ver todas las apps: lsapps
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.error("Uso: open <app|paquete>")
        val q = args.joinToString(" ")
        val r = if (q.contains('.')) {
            // Parece un package name; si falla, probar como etiqueta.
            when (val byPkg = ctx.launch(q)) {
                is AndroidController.Result.Ok -> byPkg
                is AndroidController.Result.Err -> byLabel(q, ctx)
            }
        } else {
            byLabel(q, ctx)
        }
        return toCommandResult(r)
    }

    /** Misma búsqueda que al escribir el nombre suelto: con varias candidatas no abre ninguna. */
    private fun byLabel(q: String, ctx: CommandContext): AndroidController.Result {
        val apps = try {
            ctx.apps().ifEmpty { ctx.android.listApps().map { AppMatcher.App(it.label, it.packageName) } }
        } catch (_: Exception) {
            emptyList()
        }
        return resolveByLabel(q, apps, ctx.launch)
    }

    companion object {
        internal fun toCommandResult(r: AndroidController.Result): CommandResult = when (r) {
            is AndroidController.Result.Ok -> CommandResult.EMPTY
            is AndroidController.Result.Err -> CommandResult.error(r.message)
        }

        internal fun resolveByLabel(
            q: String,
            apps: List<AppMatcher.App>,
            launch: (String) -> AndroidController.Result,
        ): AndroidController.Result = when (val m = AppMatcher.resolve(q, apps)) {
            is AppMatcher.Match.None -> AndroidController.Result.Err("Ninguna app coincide con '$q'.")
            is AppMatcher.Match.One -> launch(m.app.packageName)
            is AppMatcher.Match.Many -> {
                val list = m.apps.take(20).joinToString("\n") { "  ${it.label}" }
                val more = if (m.apps.size > 20) "\n  ... y ${m.apps.size - 20} más" else ""
                AndroidController.Result.Err("Coinciden varias apps; escribe una:\n$list$more")
            }
        }
    }
}
