/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.AppMatcher
import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.system.AndroidController

class OpenCommand : Command {
    override val name = "open"
    override val aliases = listOf("launch", "app")
    override val summary = "Launch an app by name or package"
    override val usage = "open <app|package>"
    override val manual = """
        |open — launch an installed app
        |
        |Matches by display name or package name.
        |If multiple apps match, lists them so you can narrow it down.
        |Examples:
        |  open Chrome
        |  open com.android.settings
        |
        |List all apps: apps
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.error("Usage: open <app|package>")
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
            is AppMatcher.Match.None -> AndroidController.Result.Err("No app matches '$q'.")
            is AppMatcher.Match.One -> launch(m.app.packageName)
            is AppMatcher.Match.Many -> {
                val list = m.apps.take(20).joinToString("\n") { "  ${it.label}" }
                val more = if (m.apps.size > 20) "\n  ... and ${m.apps.size - 20} more" else ""
                AndroidController.Result.Err("Multiple apps match; type one:\n$list$more")
            }
        }
    }
}
