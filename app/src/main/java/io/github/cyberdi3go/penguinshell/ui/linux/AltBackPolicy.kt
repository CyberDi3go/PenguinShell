/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

/**
 * a quién va «Atrás» en pantalla completa. Un panel o una búsqueda se cierran
 * antes de la salida de emergencia (^C → SIGTERM → SIGKILL).
 */
object AltBackPolicy {
    enum class Target { SEARCH, PANEL, EMERGENCY }

    fun decide(searchOpen: Boolean, onTerminal: Boolean): Target = when {
        searchOpen -> Target.SEARCH
        !onTerminal -> Target.PANEL
        else -> Target.EMERGENCY
    }
}
