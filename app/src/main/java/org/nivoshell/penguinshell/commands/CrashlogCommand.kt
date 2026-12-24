/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.CrashLog

/** muestra el último fallo registrado (solo lectura); `crashlog clear` lo borra. */
class CrashlogCommand : Command {
    override val name = "crashlog"
    override val summary = "Muestra el último fallo registrado (solo en el móvil)"
    override val usage = "crashlog [clear]"
    override val manual = """
        |crashlog        muestra el último fallo registrado o el último cierre anormal de Linux
        |crashlog clear  borra el registro de fallos
        |Se guarda solo en la carpeta privada de la app. Nunca se envía a ningún sitio.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult = when {
        args.isEmpty() -> CrashLog.last()?.let { CommandResult.ok(*it.lines().toTypedArray()) }
            ?: CommandResult.info("No hay fallos registrados.")
        args.size == 1 && args[0] == "clear" ->
            if (CrashLog.clear() || CrashLog.read() == null) CommandResult.info("Registro de fallos borrado.")
            else CommandResult.error("crashlog: no se pudo borrar el registro")
        else -> CommandResult.error("crashlog: uso: $usage")
    }
}
