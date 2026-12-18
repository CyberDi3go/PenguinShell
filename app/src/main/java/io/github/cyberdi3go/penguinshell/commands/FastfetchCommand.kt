/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.ui.fastfetch.DeviceInfoCollector
import io.github.cyberdi3go.penguinshell.ui.fastfetch.FastfetchFormatter
import io.github.cyberdi3go.penguinshell.ui.fastfetch.TerminalMetrics
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes

/** fastfetch propio: datos con APIs públicas y sin permisos; formato del módulo de UI. */
class FastfetchCommand : Command {
    override val name = "fastfetch"
    override val aliases = listOf("neofetch")
    override val summary = "System summary with logo"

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
        CommandResult.error("fastfetch: could not read system info")
    }
}
