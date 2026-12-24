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

class AppsCommand : Command {
    override val name = "lsapps"
    override val aliases = listOf("apps")
    override val summary = "Lista las apps instaladas"
    override val usage = "lsapps [filtro|@grupo]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val filter = args.joinToString(" ").trim()
 // 1.2.10: `apps @games` = apps del grupo.
        if (filter.startsWith("@") && filter.length > 1) {
            val g = org.nivoshell.penguinshell.core.AppTags.normName(filter.substring(1))
                ?: return CommandResult.error("lsapps: nombre de grupo no válido")
            return TagCommand.list(g, ctx.store.tags()[g], ctx)
        }
 // 1.2.13: lista del motor (sin ocultas y en el orden de `set app-sort`).
        var list = ctx.apps().ifEmpty {
            val hidden = ctx.store.hidden()
            ctx.android.listApps().map { AppMatcher.App(it.label, it.packageName) }
                .filter { it.packageName !in hidden && it.packageName != ctx.appContext.packageName }
        }
        if (filter.isNotEmpty()) list = list.filter(AppMatcher.labelFilter(filter))
        if (list.isEmpty()) return CommandResult.info("(no hay apps)")
        val c = ctx.columns
        val labelW = if (c <= 0) 28 else (list.maxOf { it.label.length }).coerceIn(8, maxOf(8, minOf(28, c / 2 - 2)))
        val lines = list.flatMap { TextLayout.row(it.label, it.packageName, labelW, c) }
        return CommandResult.ok(*lines.toTypedArray())
    }
}
