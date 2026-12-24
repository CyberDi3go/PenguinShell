/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.OutputLine
import org.nivoshell.penguinshell.data.ConfigIo
import org.nivoshell.penguinshell.data.ConfigParser
import org.nivoshell.penguinshell.system.AndroidController

/** `config`: el archivo de configuración legible (ver, exportar, importar con diff y Intro). */
class ConfigCommand : Command {
    override val name = "config"
    override val summary = "Fichero de configuración: ver, exportar, importar y restablecer"
    override val usage = "config [show|export [clip|file]|import [clip]|apply|reset]"
    override val manual = """
        |config — fichero de configuración (clave = valor)
        |
        |Uso
        |  config show            muestra la configuración (ajustes, favoritas, alias y grupos)
        |  config export          la guarda en Descargas (.txt)
        |  config export clip     la copia al portapapeles
        |  config export file     elige dónde guardarla (selector del sistema)
        |  config import          elige un fichero con el selector del sistema
        |  config import clip     la lee del portapapeles
        |  config reset           vuelve a los valores iniciales
        |  config apply           aplica los cambios pendientes (igual que Intro en una línea vacía)
        |
        |Formato
        |  # comentario
        |  user = user
        |  header = off
        |  fav = Maps
        |  alias.yt = open youtube
        |
        |Importar y restablecer nunca se aplican solos: enseñan los cambios y esperan a que
        |pulses Intro en una línea vacía (o 'config apply'). Cualquier otra orden cancela.
        |El fichero nunca ejecuta órdenes. Máximo ${ConfigParser.MAX_BYTES / 1024} KB y ${ConfigParser.MAX_LINES} líneas;
        |una clave desconocida o un valor no válido anula el fichero entero.
        |Un alias no puede sustituir a exit, home, android ni a las órdenes propias.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val cfg = ctx.config ?: return CommandResult.error("config: los ajustes no están disponibles")
        val sub = args.firstOrNull()?.lowercase()
        val opt = args.getOrNull(1)?.lowercase()
        return when (sub) {
            null, "show", "cat" -> CommandResult.ok(*cfg.render().trimEnd().lines().toTypedArray())
            "export" -> when (opt) {
                null -> try {
                    val file = ConfigIo.exportToDownloads(ctx.appContext, cfg.render())
                    CommandResult.info("Configuración guardada en Descargas/$file")
                } catch (e: Exception) {
                    CommandResult.error("config export: no se pudo guardar (${e.javaClass.simpleName})")
                }
                "clip" -> when (val r = ctx.android.clipboardSet(cfg.render())) {
                    is AndroidController.Result.Ok -> CommandResult.info("Configuración copiada al portapapeles.")
                    is AndroidController.Result.Err -> CommandResult.error(r.message)
                }
                "file" -> CommandResult(
                    lines = listOf(OutputLine("Elige dónde guardarla...", OutputLine.Kind.INFO)),
                    action = CommandResult.Action.EXPORT_CONFIG_FILE,
                    actionArg = cfg.render(),
                )
                else -> CommandResult.error("Uso: config export [clip|file]")
            }
            "import" -> when (opt) {
                null -> CommandResult(
                    lines = listOf(OutputLine("Elige el fichero de configuración...", OutputLine.Kind.INFO)),
                    action = CommandResult.Action.PICK_CONFIG_FILE,
                )
                "clip" -> {
                    val text = ctx.android.clipboardGet()
                    if (text.isBlank()) CommandResult.error("config import: el portapapeles está vacío")
                    else cfg.stage(text, "clipboard")
                }
                else -> CommandResult.error("Uso: config import [clip]")
            }
            "apply" -> cfg.apply()
            "reset" -> cfg.stageReset()
            "cancel" -> if (cfg.cancel()) CommandResult.info("config: cancelado.") else CommandResult.EMPTY
            else -> CommandResult.error("Uso: $usage")
        }
    }
}
