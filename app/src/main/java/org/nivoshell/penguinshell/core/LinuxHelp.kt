/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import org.nivoshell.penguinshell.ui.linux.LinuxHelpTexts

/** ayuda de Linux (root, TAB, ajustes) para `help linux` y el manual. Textos de la UI. */
object LinuxHelp {
    val LINES: List<String> get() = LinuxHelpTexts.ROOT + LinuxHelpTexts.TAB + LinuxHelpTexts.SETTINGS +
        listOf(
            "debian-ui      Abre o recupera Xfce. En el primer inicio prepara Debian sin conexión.",
            "debian-ui status   Estado del escritorio.   debian-ui stop   Cerrar con confirmación.",
            "Routing: '!cmd' always runs in Linux; 'open <app>' or '@app' always opens the app.",
            "Order: launcher commands, then Linux commands (PATH), then apps. 'which <name>' tells where it goes.",
            "Linux starts on the first Linux command and stops after the idle time; typing an app name never starts it.",
        )

    val TEXT: String get() = LINES.joinToString("\n")
}
