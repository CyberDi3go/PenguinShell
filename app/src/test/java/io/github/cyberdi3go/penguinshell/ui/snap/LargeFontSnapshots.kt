/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.snap

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.cyberdi3go.penguinshell.ui.settings.SettingsScreen
import io.github.cyberdi3go.penguinshell.ui.snap.DesignSnapshots.Companion.cmd
import io.github.cyberdi3go.penguinshell.ui.snap.DesignSnapshots.Companion.out
import io.github.cyberdi3go.penguinshell.ui.snap.DesignSnapshots.Companion.sys
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes
import org.junit.Rule
import org.junit.Test

/** Pantalla estrecha (360 dp) con la letra del sistema al máximo (200 %). */
class LargeFontSnapshots {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 720, screenHeight = 1560, xdpi = 320, ydpi = 320,
            density = com.android.resources.Density.XHIGH, fontScale = 2.0f,
        ),
        theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false,
        useDeviceResolution = true,
    )

    @Test fun t11_letra_maxima_terminal() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize().background(TerminalThemes.Minimo.background)) {
            Term(
                lines = listOf(cmd("battery"), out("Battery: 84%")),
                input = "ca",
                suggestions = listOf("open Calculadora", "open Calendario", "open Cámara"),
            )
        }
    }

    @Test fun t12_letra_maxima_ajustes() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize().background(TerminalThemes.Minimo.background)) {
            SettingsScreen(TerminalThemes.Minimo, DesignSnapshots.SETTINGS_UI, onWrite = {}, onEmergencyExit = {}, onBack = {})
        }
    }
}
