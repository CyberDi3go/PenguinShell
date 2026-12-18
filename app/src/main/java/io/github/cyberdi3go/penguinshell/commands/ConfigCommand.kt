/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.core.OutputLine
import io.github.cyberdi3go.penguinshell.data.ConfigIo
import io.github.cyberdi3go.penguinshell.data.ConfigParser
import io.github.cyberdi3go.penguinshell.system.AndroidController

/** `config`: el archivo de configuración legible (ver, exportar, importar con diff y Intro). */
class ConfigCommand : Command {
    override val name = "config"
    override val summary = "Configuration file: show, export, import, reset"
    override val usage = "config [show|export [clip|file]|import [clip]|apply|reset]"
    override val manual = """
        |config — configuration file (key = value)
        |
        |Usage
        |  config show            print config (settings, favorites, aliases, groups)
        |  config export          save to Downloads (.txt)
        |  config export clip     copy to clipboard
        |  config export file     choose where to save (system file picker)
        |  config import          pick a file with the system picker
        |  config import clip     read from clipboard
        |  config reset           reset to default values
        |  config apply           apply pending changes (same as Enter on empty line)
        |
        |Format
        |  # comment
        |  user = user
        |  header = off
        |  fav = Maps
        |  alias.yt = open youtube
        |
        |Import and reset never apply automatically: they show a diff and wait for
        |Enter on an empty line (or 'config apply'). Any other command cancels.
        |Config files never execute commands. Max ${ConfigParser.MAX_BYTES / 1024} KB and ${ConfigParser.MAX_LINES} lines;
        |any unknown key or invalid value rejects the whole file.
        |Aliases cannot override exit, home, android, or built-in commands.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val cfg = ctx.config ?: return CommandResult.error("config: settings unavailable")
        val sub = args.firstOrNull()?.lowercase()
        val opt = args.getOrNull(1)?.lowercase()
        return when (sub) {
            null, "show", "cat" -> CommandResult.ok(*cfg.render().trimEnd().lines().toTypedArray())
            "export" -> when (opt) {
                null -> try {
                    val file = ConfigIo.exportToDownloads(ctx.appContext, cfg.render())
                    CommandResult.info("Configuration saved to Downloads/$file")
                } catch (e: Exception) {
                    CommandResult.error("config export: could not save (${e.javaClass.simpleName})")
                }
                "clip" -> when (val r = ctx.android.clipboardSet(cfg.render())) {
                    is AndroidController.Result.Ok -> CommandResult.info("Configuration copied to clipboard.")
                    is AndroidController.Result.Err -> CommandResult.error(r.message)
                }
                "file" -> CommandResult(
                    lines = listOf(OutputLine("Choose where to save...", OutputLine.Kind.INFO)),
                    action = CommandResult.Action.EXPORT_CONFIG_FILE,
                    actionArg = cfg.render(),
                )
                else -> CommandResult.error("Usage: config export [clip|file]")
            }
            "import" -> when (opt) {
                null -> CommandResult(
                    lines = listOf(OutputLine("Choose configuration file...", OutputLine.Kind.INFO)),
                    action = CommandResult.Action.PICK_CONFIG_FILE,
                )
                "clip" -> {
                    val text = ctx.android.clipboardGet()
                    if (text.isBlank()) CommandResult.error("config import: clipboard is empty")
                    else cfg.stage(text, "clipboard")
                }
                else -> CommandResult.error("Usage: config import [clip]")
            }
            "apply" -> cfg.apply()
            "reset" -> cfg.stageReset()
            "cancel" -> if (cfg.cancel()) CommandResult.info("config: cancelled.") else CommandResult.EMPTY
            else -> CommandResult.error("Usage: $usage")
        }
    }
}
