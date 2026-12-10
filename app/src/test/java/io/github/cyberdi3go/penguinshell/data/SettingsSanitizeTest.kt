/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.data

import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsSanitizeTest {
    @Test fun vaciosYDemasiadoLargos() {
        val t = SettingsStoreImpl.sanitize(TerminalSettings(user = "   ", host = "   ", themeId = "verde"))
        assertEquals("user", t.user)
        assertEquals("android", t.host)
        val longName = SettingsStoreImpl.sanitize(TerminalSettings(user = "a".repeat(80), host = "b".repeat(80)))
        assertEquals(32, longName.user.length)
        assertEquals("android", longName.host) // no se recorta; un host inválido no se guarda (DEFAULT en sanitize)
    }

    @Test fun temaYTamanoFuente() {
        assertEquals("carbon", SettingsStoreImpl.sanitize(TerminalSettings(themeId = "no-existe")).themeId)
        assertEquals("matrix", SettingsStoreImpl.sanitize(TerminalSettings(themeId = "matrix")).themeId)
        assertEquals(10f, SettingsStoreImpl.sanitize(TerminalSettings(fontSizeSp = -10f)).fontSizeSp, 0f)
        assertEquals(10f, SettingsStoreImpl.sanitize(TerminalSettings(fontSizeSp = 8f)).fontSizeSp, 0f)
        assertEquals(28f, SettingsStoreImpl.sanitize(TerminalSettings(fontSizeSp = 40f)).fontSizeSp, 0f)
        assertEquals(28f, SettingsStoreImpl.sanitize(TerminalSettings(fontSizeSp = 999f)).fontSizeSp, 0f)
        assertEquals(15f, SettingsStoreImpl.sanitize(TerminalSettings(fontSizeSp = Float.NaN)).fontSizeSp, 0f)
        assertEquals(15f, SettingsStoreImpl.sanitize(TerminalSettings(fontSizeSp = Float.POSITIVE_INFINITY)).fontSizeSp, 0f)
    }

    @Test fun favoritas() {
        val s = SettingsStoreImpl.sanitize(
            TerminalSettings(favorites = listOf("  ", "Maps", "Maps", "a".repeat(300))),
        )
        assertEquals(2, s.favorites.size)
        assertEquals("Maps", s.favorites[0])
        assertEquals(200, s.favorites[1].length)

        val many = SettingsStoreImpl.sanitize(
            TerminalSettings(favorites = (1..80).map { "app$it" }),
        )
        assertEquals(SettingsStoreImpl.MAX_FAVS, many.favorites.size)
        assertEquals(50, many.favorites.size)
    }
}
