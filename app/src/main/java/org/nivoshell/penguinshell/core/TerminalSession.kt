/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import android.content.Context
import org.nivoshell.penguinshell.api.EmergencyExit
import org.nivoshell.penguinshell.api.SettingsStore
import org.nivoshell.penguinshell.api.TerminalEngine
import org.nivoshell.penguinshell.data.SettingsStoreImpl
import org.nivoshell.penguinshell.system.EmergencyExitImpl

/** Punto de entrada único: motor + ajustes + salida de emergencia. */
class TerminalSession private constructor(
    val engine: TerminalEngine,
    val settings: SettingsStore,
    val emergencyExit: EmergencyExit,
) {
    companion object {
        fun create(context: Context): TerminalSession {
            val settings = SettingsStoreImpl(context)
            val emergency = EmergencyExitImpl()
            val engine = TerminalEngineImpl(context, settings, emergency)
            return TerminalSession(engine, settings, emergency)
        }
    }
}
