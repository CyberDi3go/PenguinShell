/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import android.content.Context
import io.github.cyberdi3go.penguinshell.api.EmergencyExit
import io.github.cyberdi3go.penguinshell.api.SettingsStore
import io.github.cyberdi3go.penguinshell.data.LocalStore
import io.github.cyberdi3go.penguinshell.system.AndroidController

/**
 * Lo que un comando puede usar. Se pasa explícitamente (sin singletons) para que
 * la lógica sea testeable y no dependa de Compose.
 */
class CommandContext(
    val android: AndroidController,
    val registry: CommandRegistry,
    val env: MutableMap<String, String>,
    val history: List<String>,
    val appContext: Context,
    val emergencyExit: EmergencyExit,
    val store: LocalStore,
    /** Ajustes compartidos con la UI (favoritas, cabecera…). null en tests. */
    val settings: SettingsStore? = null,
    /** `config` (diff y confirmación pendiente). null en tests. */
    val config: ConfigManager? = null,
    /** Columnas visibles de la terminal (0 = desconocido: no se parte el texto). */
    val columns: Int = 0,
    /** 1.2.9: apps instaladas (caché del motor), para `type`/`which`. */
    val apps: () -> List<AppMatcher.App> = { emptyList() },
    /** 1.2.13: todas las apps, también las ocultas (`hide`/`unhide`/`shortcuts`). */
    val allApps: () -> List<AppMatcher.App> = apps,
    /** 1.2.13: abrir una app y anotar su uso (para `set app-sort`). */
    val launch: (String) -> AndroidController.Result = android::openAppByPackage,
)
