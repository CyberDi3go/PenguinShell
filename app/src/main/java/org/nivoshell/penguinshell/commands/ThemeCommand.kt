/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.ui.theme.ThemePreview

class ThemeCommand : Command {
    override val name = "theme"
    override val summary = "Cambia el tema de color de la terminal"
    override val usage = "theme [list|nombre]"
    override val manual = """
        |theme — cambia el tema de color
        |
        |Sin nada detrás o con "list": enseña cada tema con sus colores (* = actual).
        |Con el nombre de un tema: lo aplica. Tab completa los nombres.
        |Clásicos: carbon (el inicial), amber-crt y green-crt. OLED de negro puro y un color: crimson, electric, matrix, ice, blaze, toxic y silver.
        |Los nombres antiguos siguen valiendo: los que cambiaron llevan al nuevo y los retirados, a carbon.
        |Temas: ${org.nivoshell.penguinshell.data.SettingsStoreImpl.THEMES.joinToString(", ")}.
    """.trimMargin()

    private val known = org.nivoshell.penguinshell.data.SettingsStoreImpl.THEMES.toList()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty() || (args.size == 1 && args[0].lowercase() == "list")) {
            val current = try { ctx.settings?.settings?.value?.themeId } catch (_: Exception) { null }
            return CommandResult.ok(*ThemePreview.lines(current).toTypedArray())
        }
        val id = org.nivoshell.penguinshell.data.SettingsStoreImpl.normalizeTheme(args[0])
            ?: return CommandResult.error("theme: tema desconocido '${args[0].lowercase().take(40)}'. Temas: ${known.joinToString(", ")}")
        return CommandResult(
            lines = listOf(
                org.nivoshell.penguinshell.core.OutputLine(
                    "Tema → $id",
                    org.nivoshell.penguinshell.core.OutputLine.Kind.INFO,
                ),
            ),
            action = CommandResult.Action.SET_THEME,
            actionArg = id,
        )
    }
}
