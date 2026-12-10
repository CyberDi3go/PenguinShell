/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.fake

import androidx.core.content.edit
import android.content.Context
import io.github.cyberdi3go.penguinshell.api.SettingsStore
import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Ajustes provisionales. Guarda en SharedPreferences privadas (apply() asíncrono,
 * sin bloquear el hilo principal). Con [context] nulo trabaja solo en memoria.
 * LOGICA lo sustituye por el SettingsStore real del módulo `data`.
 */
class FakeSettingsStore(context: Context?) : SettingsStore {
    private val prefs = context?.applicationContext
        ?.getSharedPreferences("ui_fake_settings", Context.MODE_PRIVATE)

    private val state = MutableStateFlow(load())
    override val settings: StateFlow<TerminalSettings> = state.asStateFlow()

    override fun update(transform: (TerminalSettings) -> TerminalSettings) {
        state.update(transform)
        save(state.value)
    }

    private fun load(): TerminalSettings {
        val p = prefs ?: return TerminalSettings()
        val d = TerminalSettings()
        return TerminalSettings(
            user = p.getString("user", d.user) ?: d.user,
            host = p.getString("host", d.host) ?: d.host,
            themeId = p.getString("themeId", d.themeId) ?: d.themeId,
            fontSizeSp = p.getFloat("fontSizeSp", d.fontSizeSp),
        )
    }

    private fun save(s: TerminalSettings) {
        prefs?.edit {
            putString("user", s.user)
            putString("host", s.host)
            putString("themeId", s.themeId)
            putFloat("fontSizeSp", s.fontSizeSp)
        }
    }
}
