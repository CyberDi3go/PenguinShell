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
            "Reparto: '!orden' siempre va a Linux; 'open <app>' o '@app' siempre abre la app.",
            "Orden: primero el launcher, después Linux (PATH) y al final las apps. 'which <nombre>' dice adónde va.",
            "Linux arranca con la primera orden de Linux y se para tras un rato sin uso; escribir el nombre de una app nunca lo arranca.",
        )

    val TEXT: String get() = LINES.joinToString("\n")
}
