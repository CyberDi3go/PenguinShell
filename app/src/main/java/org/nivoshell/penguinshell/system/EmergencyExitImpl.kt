/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.system

import android.content.Context
import org.nivoshell.penguinshell.api.EmergencyExit

/**
 * Salida de emergencia para el botón de pánico de la UI.
 * Independiente del motor de comandos y de proot.
 */
class EmergencyExitImpl : EmergencyExit {
    override fun openHomeChooser(context: Context) {
        AndroidController(context.applicationContext).openHomeChooser()
    }
}
