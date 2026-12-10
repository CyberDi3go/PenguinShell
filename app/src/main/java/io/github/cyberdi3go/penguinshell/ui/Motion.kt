/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.compositionLocalOf

/**
 * Animaciones activas (fundido de paneles, fundido de salida y parpadeo del cursor).
 * Se apagan si el sistema las tiene quitadas (ANIMATOR_DURATION_SCALE == 0,
 * «Quitar animaciones») o con `set anim off` ([api.TerminalSettings.anim]).
 * Solo se anima la opacidad (≤ 150 ms): el texto se pinta al instante y nada
 * retrasa la entrada ni el pánico.
 */
val LocalAnimationsEnabled = compositionLocalOf { true }

const val OUTPUT_FADE_MS = 150

object Motion {
    fun systemAnimationsEnabled(context: Context): Boolean = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }.getOrDefault(true)
}
