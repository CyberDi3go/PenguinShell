/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

class HistoryCommand : Command {
    override val name = "history"
    override val summary = "Show or clear the command history"
    override val usage = "history [n|clear|-c]"
    override val manual = """
        |history — commands typed before
        |
        |  history          all (numbered)
        |  history 20       last 20
        |  history clear    delete everything saved: launcher history, Linux predictor,
        |                   and the saved session (scrollback and directory). Alias: history -c
        |  history | grep open   search it
        |  !!               run the last command again (!! | grep x works too)
        |  !12              run command number 12
        |  !-2              the one before last
        |  !open            the last one starting with 'open'
        |Repeated commands are saved once. Not saved, ever: a line starting with a space, an empty
        |line, and anything typed while the terminal has echo off (passwords).
        |The history is kept only in private app storage (excluded from backups), at most 1000
        |entries (oldest dropped first).
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.size == 1 && (args[0] == "clear" || args[0] == "-c")) {
            // Normalmente lo atiende CommandEngine (también borra lo registrado en HistoryClear).
            ctx.store.clearHistory()
            val failed = io.github.cyberdi3go.penguinshell.core.HistoryClear.clearAll()
            return if (failed.isEmpty()) CommandResult.info("History cleared (launcher, Linux predictor, saved session).")
            else CommandResult.error("history: could not clear everything (${failed.joinToString()})")
        }
        val n = args.firstOrNull()?.toIntOrNull()
        val items = if (n != null && n > 0) ctx.history.takeLast(n) else ctx.history
        if (items.isEmpty()) return CommandResult.info("(history empty)")
        val start = ctx.history.size - items.size + 1
        val lines = items.mapIndexed { i, line -> "  ${start + i}  $line" }
        return CommandResult.ok(*lines.toTypedArray())
    }
}
