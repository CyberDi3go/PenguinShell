/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.SettingsStore
import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigManagerTest {
    private class MemStore(s: TerminalSettings = TerminalSettings()) : SettingsStore {
        val flow = MutableStateFlow(s)
        override val settings: StateFlow<TerminalSettings> = flow
        override fun update(transform: (TerminalSettings) -> TerminalSettings) { flow.value = transform(flow.value) }
    }

    private val registry = CommandsBootstrap.buildRegistry()
    private val store = MemStore()
    private val aliases = LinkedHashMap<String, String>()
    private val cfg = ConfigManager(store, { aliases.toMap() }, { k, v -> aliases[k] = v }, { registry.find(it) != null })

    @Test fun importEnsenaDiffYNoAplicaHastaConfirmar() {
        val r = cfg.stage("header = on\nuser = user\nalias.yt = open youtube\n", "el archivo")
        assertTrue(cfg.hasPending)
        val text = r.lines.joinToString("\n") { it.text }
        assertTrue(text, text.contains("header: off → on"))
        assertTrue(text.contains("Enter"))
        // Nada aplicado todavía.
        assertFalse(store.settings.value.showHeader)
        assertTrue(aliases.isEmpty())
        cfg.apply()
        assertTrue(store.settings.value.showHeader)
        assertEquals("user", store.settings.value.user)
        assertEquals("open youtube", aliases["yt"])
        assertFalse(cfg.hasPending)
    }

    @Test fun cancelarNoAplica() {
        cfg.stage("header = on", "x")
        assertTrue(cfg.cancel())
        assertFalse(store.settings.value.showHeader)
        assertEquals(1, cfg.apply().exitCode)
    }

    @Test fun archivoMaloNoDejaNadaPendiente() {
        cfg.stage("header = on", "x")
        val r = cfg.stage("header = on\nalias.exit = open maps", "x")
        assertEquals(1, r.exitCode)
        assertFalse(cfg.hasPending)
        assertNull(aliases["exit"])
    }

    @Test fun sinCambios() {
        cfg.stage("header = off", "x")
        assertFalse(cfg.hasPending)
    }

    @Test fun resetPideConfirmacionYCambiaTema() {
        store.flow.value = TerminalSettings(showHeader = true, themeId = "nord", favorites = listOf("Maps"))
        cfg.stageReset()
        assertTrue(cfg.hasPending)
        assertTrue(store.settings.value.showHeader)
        val r = cfg.apply()
        assertFalse(store.settings.value.showHeader)
        assertEquals(listOf("Maps"), store.settings.value.favorites)
        assertEquals(CommandResult.Action.SET_THEME, r.action)
    }
}
