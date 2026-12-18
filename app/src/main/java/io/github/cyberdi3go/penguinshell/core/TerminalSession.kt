/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import android.content.Context
import io.github.cyberdi3go.penguinshell.api.EmergencyExit
import io.github.cyberdi3go.penguinshell.api.SettingsStore
import io.github.cyberdi3go.penguinshell.api.TerminalEngine
import io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl
import io.github.cyberdi3go.penguinshell.system.EmergencyExitImpl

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
