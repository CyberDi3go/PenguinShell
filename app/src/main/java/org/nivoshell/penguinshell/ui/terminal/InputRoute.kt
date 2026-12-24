/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

import org.nivoshell.penguinshell.core.LineRouter

/**
 * puente de la UI hacia [LineRouter] (enrutado del launcher unificado). Lógica pura.
 */
object InputRoute {
    fun route(
        line: String,
        isLauncherCommand: (String) -> Boolean,
        hasGuestCommand: (String) -> Boolean,
        realLinux: Boolean = false,
    ): LineRouter.Route = LineRouter.route(line, isLauncherCommand, hasGuestCommand, realLinux)

 /**
 * En una sesión Linux abierta, las subórdenes propias de `linux` (`red`, `install`, `log`…)
 * siguen llegando al launcher para que p. ej. `linux red off` lance el diálogo de reinicio.
 */
    fun isLauncherControlInSession(line: String): Boolean {
        val t = line.trim()
        val first = t.substringBefore(' ').substringBefore('\t')
        val rest = t.substring(first.length).trimStart()
        if (!first.equals("linux", ignoreCase = true) || rest.isEmpty()) return false
        return rest.substringBefore(' ').lowercase() in LineRouter.LINUX_SUBCOMMANDS
    }
}
