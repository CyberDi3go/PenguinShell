/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.core.TextLayout

class AppsCommand : Command {
    override val name = "apps"
    override val aliases = listOf("lsapps")
    override val summary = "List installed launcher apps"
    override val usage = "apps [filter|@group]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val filter = args.joinToString(" ").trim()
 // 1.2.10: `apps @games` = apps del grupo.
        if (filter.startsWith("@") && filter.length > 1) {
            val g = io.github.cyberdi3go.penguinshell.core.AppTags.normName(filter.substring(1))
                ?: return CommandResult.error("apps: invalid group name")
            return TagCommand.list(g, ctx.store.tags()[g], ctx)
        }
 // 1.2.13: lista del motor (sin ocultas y en el orden de `set app-sort`).
        var list = ctx.apps().ifEmpty {
            val hidden = ctx.store.hidden()
            ctx.android.listApps().map { io.github.cyberdi3go.penguinshell.core.AppMatcher.App(it.label, it.packageName) }
                .filter { it.packageName !in hidden && it.packageName != ctx.appContext.packageName }
        }
        if (filter.isNotEmpty()) {
 // mismo criterio que el matcher (sin tildes, mayúsculas ni signos), sin difusas.
            list = list.filter {
                (io.github.cyberdi3go.penguinshell.core.AppMatcher.score(filter, it) ?: 9) <= 4 ||
                    it.packageName.contains(filter, ignoreCase = true)
            }
        }
        if (list.isEmpty()) return CommandResult.info("(no apps)")
        val c = ctx.columns
        val labelW = if (c <= 0) 28 else (list.maxOf { it.label.length }).coerceIn(8, maxOf(8, minOf(28, c / 2 - 2)))
        val lines = list.flatMap { TextLayout.row(it.label, it.packageName, labelW, c) }
        return CommandResult.ok(*lines.toTypedArray())
    }
}
