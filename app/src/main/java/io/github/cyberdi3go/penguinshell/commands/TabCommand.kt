/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.core.TabRules

/**
 * `tab` para help/man/autocompletado. La orden la atiende la pantalla (TerminalViewModel) antes de
 * llegar aquí; si llega por otro camino, solo explica el uso.
 */
class TabCommand : Command {
    override val name = "tab"
    override val summary = "Extra Debian terminals (tabs)"
    override val usage = TabRules.USAGE
    override val manual = """
        tab new        open another Debian terminal (up to ${TabRules.MAX})
        tab list       list the open tabs (also plain 'tab')
        tab <n>        switch to tab n (tab 1 is this terminal)
        tab next       switch to the next tab
        tab close [n]  close tab n (default: the current one)

        Each tab has its own shell, scrollback and history (~/.bash_history_tab<n>).
        Tap + / n/N / × at the right end of the extra-keys row.
        While other tabs are open, 'linux install/reset/remove' and backup import wait.
    """.trimIndent()

 /** Sin Linux (o si llega por otro camino que la pantalla), solo explica por qué no hay pestañas. */
    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult.error(io.github.cyberdi3go.penguinshell.api.NoLinuxProvider.tabUnavailableReason() ?: "usage: ${TabRules.USAGE}")
}
