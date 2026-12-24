/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.BuildConfig
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

class DoctorCommand : Command {
    override val name = "doctor"
    override val summary = "Diagnóstico rápido de la app y su entorno"
    override val usage = "doctor"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val lines = ArrayList<String>()
        lines += "Penguin Shell ${BuildConfig.VERSION_NAME} — doctor"
        lines += "-".repeat(lines.first().length)
        lines += "Modo: órdenes propias de Android y personalización (sin conexión)"
        lines += org.nivoshell.penguinshell.core.StartupTrace.line()
        lines += "Órdenes registradas: ${ctx.registry.all().size}"
        lines += "Historial (sesión): ${ctx.history.size}"
        lines += "Launcher predeterminado: " + if (ctx.android.isDefaultHome()) "yes" else "no"
        lines += ctx.android.batteryInfo()
        lines += "Datos guardados: ${ctx.store.notes().size} notas, ${ctx.store.todos().size} tareas, ${ctx.store.aliases().size} alias, ${ctx.settings?.settings?.value?.favorites?.size ?: 0} favoritas"
        lines += "Salida de emergencia: home | exit | android → selector de launcher"
        lines += "OK"
        return CommandResult.ok(*lines.toTypedArray())
    }
}
