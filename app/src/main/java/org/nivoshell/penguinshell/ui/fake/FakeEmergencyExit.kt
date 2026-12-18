/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.fake

import android.content.Context
import org.nivoshell.penguinshell.api.EmergencyExit
import org.nivoshell.penguinshell.ui.components.EmergencyFallback

/**
 * Salida de emergencia provisional (funciona de verdad): selector HOME con chooser,
 * con respaldo a Settings.ACTION_HOME_SETTINGS. LOGICA la sustituye por la de `system`.
 */
object FakeEmergencyExit : EmergencyExit {
    override fun openHomeChooser(context: Context) {
        EmergencyFallback.openHomeChooser(context)
    }
}
