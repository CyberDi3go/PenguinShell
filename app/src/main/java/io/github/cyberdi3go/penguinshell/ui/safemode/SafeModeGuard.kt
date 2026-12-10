/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.safemode

import androidx.core.content.edit
import android.content.Context

/**
 * Marca de arranque: se pone antes de iniciar el motor y se quita al terminar bien.
 * Si al abrir la app la marca sigue puesta, el arranque anterior murió a medias
 * y la UI abre directamente en modo seguro (sin cargar el motor).
 */
class SafeModeGuard(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("ui_safe_mode", Context.MODE_PRIVATE)

    fun previousStartCrashed(): Boolean = prefs.getBoolean(KEY, false)

    /** commit() a propósito: la marca debe estar en disco antes de arrancar el motor. */
    @android.annotation.SuppressLint("ApplySharedPref")
    fun markStarting() {
        prefs.edit(commit = true) { putBoolean(KEY, true) }
    }

    fun markStarted() {
        prefs.edit { putBoolean(KEY, false) }
    }

    private companion object {
        const val KEY = "engine_starting"
    }
}
