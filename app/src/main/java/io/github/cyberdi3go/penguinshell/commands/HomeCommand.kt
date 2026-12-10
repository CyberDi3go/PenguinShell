/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

/**
 * Salida de emergencia: llama a EmergencyExit directamente (sin proot).
 * El botón de pánico de la UI usa la misma implementación, sin pasar por el motor.
 */
class HomeCommand : Command {
    override val name = "home"
    override val aliases = listOf("exit", "android", "launcher", "exitlauncher")
    override val summary = "Open Android home launcher chooser (emergency exit)"
    override val usage = "home"
    override val manual = """
        |home — emergency exit to Android launcher
        |
        |Opens the system chooser to switch to another launcher (or the stock one).
        |Use it if the terminal fails, hangs, or you want to return to normal Android.
        |
        |Aliases: exit, android, launcher, exitlauncher
        |
        |Needs no root or special permissions. Does not uninstall this app.
        |The UI panic gesture triggers the same exit without going through the engine.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        invokeExit { ctx.emergencyExit.openHomeChooser(ctx.appContext) }

    companion object {
        const val MESSAGE = "Opening Android home launcher chooser..."

        /** Invoca la salida de emergencia y devuelve el mensaje. Testeable sin Android. */
        fun invokeExit(open: () -> Unit): CommandResult = try {
            open()
            CommandResult.info(MESSAGE)
        } catch (t: Throwable) {
            CommandResult.error("Could not open launcher chooser (${t.javaClass.simpleName})")
        }
    }
}
