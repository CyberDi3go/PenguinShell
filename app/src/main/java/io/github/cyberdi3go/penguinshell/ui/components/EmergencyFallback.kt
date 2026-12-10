/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.components

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.provider.Settings
import io.github.cyberdi3go.penguinshell.api.EmergencyExit

/**
 * Red de seguridad propia de la UI. No depende del motor ni de ningún otro módulo:
 * si la [EmergencyExit] real falla, la UI cae aquí.
 */
object EmergencyFallback {

    /** Llama a [exit] y, si lanza cualquier excepción, usa la vía propia de la UI. */
    fun safeOpen(exit: EmergencyExit?, context: Context) {
        try {
            if (exit != null) {
                exit.openHomeChooser(context)
                return
            }
        } catch (_: Throwable) {
            // Seguimos con la vía de respaldo.
        }
        openHomeChooser(context)
    }

    /**
     * Abre el selector de pantalla de inicio (ACTION_MAIN + CATEGORY_HOME con chooser);
     * si no se puede, los ajustes de pantalla de inicio; y si tampoco, los ajustes generales.
     * Devuelve true si consiguió abrir algo.
     */
    fun openHomeChooser(context: Context): Boolean {
        val newTask = if (context is Activity) 0 else Intent.FLAG_ACTIVITY_NEW_TASK
        val attempts = listOf(
            {
                val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                Intent.createChooser(home, "Choose home screen")
            },
            { Intent(Settings.ACTION_HOME_SETTINGS) },
            { Intent(Settings.ACTION_SETTINGS) },
        )
        for (build in attempts) {
            try {
                context.startActivity(build().addFlags(newTask))
                return true
            } catch (_: Throwable) {
                // Probamos la siguiente vía.
            }
        }
        return false
    }
}
