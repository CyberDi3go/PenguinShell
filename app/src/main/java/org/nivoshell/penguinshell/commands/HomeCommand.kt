/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

/**
 * Salida de emergencia: llama a EmergencyExit directamente (sin proot).
 * El botón de pánico de la UI usa la misma implementación, sin pasar por el motor.
 */
class HomeCommand : Command {
    override val name = "home"
    override val aliases = listOf("exit", "android", "launcher", "exitlauncher")
    override val summary = "Abre el selector de launcher de Android (salida de emergencia)"
    override val usage = "home"
    override val manual = """
        |home — salida de emergencia al launcher de Android
        |
        |Abre el selector del sistema para cambiar a otro launcher (o al de fábrica).
        |Úsalo si la terminal falla, se cuelga o quieres volver al Android normal.
        |
        |También: exit, android, launcher, exitlauncher
        |
        |No necesita root ni permisos especiales. No desinstala esta app.
        |El gesto de emergencia hace lo mismo sin pasar por el motor.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        invokeExit { ctx.emergencyExit.openHomeChooser(ctx.appContext) }

    companion object {
        const val MESSAGE = "Abriendo el selector de launcher de Android..."

        /** Invoca la salida de emergencia y devuelve el mensaje. Testeable sin Android. */
        fun invokeExit(open: () -> Unit): CommandResult = try {
            open()
            CommandResult.info(MESSAGE)
        } catch (t: Throwable) {
            CommandResult.error("No se pudo abrir el selector de launcher (${t.javaClass.simpleName})")
        }
    }
}
