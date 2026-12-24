/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.ui.fastfetch.DeviceInfoCollector
import org.nivoshell.penguinshell.ui.fastfetch.FastfetchFormatter
import org.nivoshell.penguinshell.ui.fastfetch.TerminalMetrics
import org.nivoshell.penguinshell.ui.theme.TerminalThemes

/** fastfetch propio: datos con APIs públicas y sin permisos; formato del módulo de UI. */
class FastfetchCommand : Command {
    override val name = "fastfetch"
    override val aliases = listOf("neofetch")
    override val summary = "Resumen del sistema con logotipo"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult = try {
        val themeId = ctx.settings?.settings?.value?.themeId
        val theme = runCatching { TerminalThemes.byId(themeId) }.getOrNull()
        val info = DeviceInfoCollector.collect(
            context = ctx.appContext,
            user = ctx.env["USER"] ?: "user",
            host = ctx.env["HOSTNAME"] ?: "android",
            themeName = themeId,
        )
        CommandResult.ok(FastfetchFormatter.render(info, theme, TerminalMetrics.columns.value))
    } catch (_: Exception) {
        CommandResult.error("fastfetch: no se pudo leer la información del sistema")
    }
}
