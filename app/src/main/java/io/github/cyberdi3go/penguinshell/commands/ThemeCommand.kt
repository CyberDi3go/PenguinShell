/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.ui.theme.ThemePreview

class ThemeCommand : Command {
    override val name = "theme"
    override val summary = "Switch terminal color theme"
    override val usage = "theme [list|name]"
    override val manual = """
        |theme — switch color theme
        |
        |No arguments or "list": preview every theme in its own colors (* = current).
        |With a theme id: apply it. Tab completes the names.
        |Classics: carbon (default), amber-crt and green-crt. Pure-black one-color OLED themes: crimson, electric, matrix, ice, blaze, toxic and silver.
        |Old theme names still work: renamed ones map to their new name, retired ones to carbon.
        |Themes: ${io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl.THEMES.joinToString(", ")}.
    """.trimMargin()

    private val known = io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl.THEMES.toList()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty() || (args.size == 1 && args[0].lowercase() == "list")) {
            val current = try { ctx.settings?.settings?.value?.themeId } catch (_: Exception) { null }
            return CommandResult.ok(*ThemePreview.lines(current).toTypedArray())
        }
        val id = io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl.normalizeTheme(args[0])
            ?: return CommandResult.error("theme: unknown theme '${args[0].lowercase().take(40)}'. Themes: ${known.joinToString(", ")}")
        return CommandResult(
            lines = listOf(
                io.github.cyberdi3go.penguinshell.core.OutputLine(
                    "Theme → $id",
                    io.github.cyberdi3go.penguinshell.core.OutputLine.Kind.INFO,
                ),
            ),
            action = CommandResult.Action.SET_THEME,
            actionArg = id,
        )
    }
}
