/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.system

import android.content.Context
import io.github.cyberdi3go.penguinshell.api.EmergencyExit

/**
 * Salida de emergencia para el botón de pánico de la UI.
 * Independiente del motor de comandos y de proot.
 */
class EmergencyExitImpl : EmergencyExit {
    override fun openHomeChooser(context: Context) {
        AndroidController(context.applicationContext).openHomeChooser()
    }
}
