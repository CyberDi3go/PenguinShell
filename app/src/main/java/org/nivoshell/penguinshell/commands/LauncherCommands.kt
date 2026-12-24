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
import org.nivoshell.penguinshell.core.TextLayout

/** 1.2.13: funciones de launcher sin permisos nuevos (LauncherApps, apps ocultas, paneles). */
internal object AppPick {
    fun all(ctx: CommandContext): List<AppMatcher.App> = ctx.allApps().ifEmpty {
        try { ctx.android.listApps().map { AppMatcher.App(it.label, it.packageName) } } catch (_: Exception) { emptyList() }
    }

    /** Una app por nombre o clave exacta; si hay varias, error con la lista (nunca elige sola). */
    fun pick(name: String, q: String, apps: List<AppMatcher.App>): Pair<AppMatcher.App?, CommandResult?> {
        apps.firstOrNull { it.packageName == q }?.let { return it to null }
        return when (val m = AppMatcher.resolve(q, apps)) {
            is AppMatcher.Match.None -> null to CommandResult.error("$name: ninguna app coincide con '$q'")
            is AppMatcher.Match.One -> m.app to null
            is AppMatcher.Match.Many -> null to CommandResult.info(
                "$name: varias apps coinciden con '$q'. Escribe una:",
                *m.apps.take(12).map { "  ${it.label}" }.toTypedArray(),
            )
        }
    }

    fun rows(apps: List<AppMatcher.App>, ctx: CommandContext): List<String> {
        val c = ctx.columns
        val w = if (c <= 0) 28 else apps.maxOf { it.label.length }.coerceIn(8, maxOf(8, minOf(28, c / 2 - 2)))
        return apps.flatMap { TextLayout.row(it.label, it.packageName, w, c) }
    }
}

class HideCommand : Command {
    override val name = "hide"
    override val summary = "Oculta una app de apps, la búsqueda y las sugerencias"
    override val usage = "hide [app]"
    override val manual = """
        |hide — oculta apps
        |
        |  hide          lista las apps ocultas
        |  hide <app>    oculta una app (sigue instalada)
        |  unhide <app>  la vuelve a mostrar
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val q = args.joinToString(" ").trim()
        if (q.isEmpty()) return listHidden(ctx)
        val hidden = ctx.store.hidden()
        val visible = AppPick.all(ctx).filter { it.packageName !in hidden }
        val (app, err) = AppPick.pick(name, q, visible)
        if (app == null) return err!!
        return if (ctx.store.hide(app.packageName)) CommandResult.info("Oculta: ${app.label}")
        else CommandResult.error("hide: no se pudo ocultar ${app.label}")
    }

    companion object {
        internal fun listHidden(ctx: CommandContext): CommandResult {
            val hidden = ctx.store.hidden()
            if (hidden.isEmpty()) return CommandResult.info("(no hay apps ocultas)")
            val byKey = AppPick.all(ctx).associateBy { it.packageName }
            val apps = hidden.map { byKey[it] ?: AppMatcher.App(it, it) }.sortedBy { it.label.lowercase() }
            return CommandResult.ok(*AppPick.rows(apps, ctx).toTypedArray())
        }
    }
}

class UnhideCommand : Command {
    override val name = "unhide"
    override val summary = "Vuelve a mostrar una app oculta"
    override val usage = "unhide [app]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val q = args.joinToString(" ").trim()
        if (q.isEmpty()) return HideCommand.listHidden(ctx)
        val hidden = ctx.store.hidden()
        if (q in hidden) {
            ctx.store.unhide(q)
            return CommandResult.info("Visible: $q")
        }
        val byKey = AppPick.all(ctx).associateBy { it.packageName }
        val apps = hidden.map { byKey[it] ?: AppMatcher.App(it, it) }
        if (apps.isEmpty()) return CommandResult.error("unhide: no hay apps ocultas")
        val (app, err) = AppPick.pick(name, q, apps)
        if (app == null) return err!!
        ctx.store.unhide(app.packageName)
        return CommandResult.info("Visible: ${app.label}")
    }
}

class ShortcutsCommand : Command {
    override val name = "shortcuts"
    override val aliases = listOf("sc")
    override val summary = "Lista o abre los accesos directos de una app (solo como launcher predeterminado)"
    override val usage = "shortcuts <app> [número]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.error("Uso: $usage")
        val n = if (args.size > 1) args.last().toIntOrNull() else null
        val q = (if (n != null) args.dropLast(1) else args).joinToString(" ").trim()
        val (app, err) = AppPick.pick(name, q, AppPick.all(ctx))
        if (app == null) return err!!
        val (list, problem) = ctx.android.shortcuts(app.packageName)
        if (list == null) return CommandResult.error("shortcuts: ${problem ?: "no disponible"}")
        if (list.isEmpty()) return CommandResult.info("(${app.label} no tiene accesos directos)")
        if (n == null) {
            return CommandResult.ok(*list.mapIndexed { i, s -> "%2d  %s".format(i + 1, s.label) }.toTypedArray())
        }
        val s = list.getOrNull(n - 1) ?: return CommandResult.error("shortcuts: no existe el acceso directo $n (1-${list.size})")
        return ctx.android.startShortcut(app.packageName, s.id).toCmd()
    }
}

class NfcCommand : Command {
    override val name = "nfc"
    override val summary = "Abre el panel rápido de NFC"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        ctx.android.openPanel("nfc").toCmd()
}
