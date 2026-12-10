/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui

import androidx.core.content.edit
import android.content.Context

/** Preferencias propias de la UI que no forman parte del contrato (p. ej. ajuste de líneas). */
class UiPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ui_prefs", Context.MODE_PRIVATE)

    var wrapLines: Boolean
        get() = prefs.getBoolean("wrap_lines", true)
        set(value) {
            prefs.edit { putBoolean("wrap_lines", value) }
        }

 /** velocidad de los gestos arriba/abajo: slow | normal | fast. */
    var swipeSpeed: String
        get() = prefs.getString("swipe_speed", null) ?: io.github.cyberdi3go.penguinshell.ui.components.SwipeSpeed.DEFAULT.id
        set(value) {
            prefs.edit { putString("swipe_speed", value) }
        }
}
