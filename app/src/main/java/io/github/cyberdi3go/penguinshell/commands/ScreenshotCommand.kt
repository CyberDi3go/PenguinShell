/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

/** Guarda la terminal visible como PNG. Lo hace la UI con el selector del sistema, sin permisos. */
class ScreenshotCommand : Command {
    override val name = "screenshot"
    override val summary = "Save the terminal view as a PNG image"
    override val usage = "screenshot"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult(action = CommandResult.Action.CAPTURE_TERMINAL)
}
