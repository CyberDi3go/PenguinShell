// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioSearchTest {
    @Test fun startupSelectorIsOnTheHomePageAndSearchable() {
        for (q in listOf("", "inicio", "al abrir", "  Arranque ", "AL ABRIR PENGUINSHELL",
            "Interfaz Xfce", "interfaz grafica", "predeterminada", "Terminal", "xfce",
            "Inicio predeterminado", "Predeterminado", "por defecto", "modo por defecto",
            "modo terminal", "modo interfaz", "interfaz", "iniciar en interfaz", "interfaz predeterminada")) {
            assertTrue(q, StudioStart.matches(q))
        }
        for (q in listOf("xfce stop", "debian-ui status", "x", "blur", "fotos", "linux red off",
            "terminal de cristal", "xfce; exit", "predeterminado | cat")) {
            assertFalse(q, StudioStart.matches(q))
        }
    }

    @Test fun startupCanOfferAnImmediateLaunchWithoutChangingTheDefault() {
        assertFalse(StudioStart.showDesktopAction(false, null))
        assertTrue(StudioStart.showDesktopAction(true, null))
        for (name in listOf("xfce", "interfaz gráfica", "interfaz XFCE", "escritorio")) {
            assertTrue(name, StudioStart.matches(name))
            val shortcut = DesktopShortcut.find(name)
            assertTrue(name, StudioStart.showDesktopAction(false, shortcut))
        }
        assertFalse(StudioStart.showDesktopAction(false, DesktopShortcut.Manage))
        assertFalse(StudioStart.showDesktopAction(true, DesktopShortcut.Manage))
    }

    @Test fun crtHonoursTheExistingSwitchBeforeAThemeIsCustomized() {
        assertFalse(CrtSettings.enabled("carbon", legacyLines = false, saved = null))
        assertTrue(CrtSettings.enabled("carbon", legacyLines = true, saved = null))
        assertTrue(CrtSettings.enabled("green-crt", legacyLines = false, saved = null))
        assertFalse(CrtSettings.enabled("green-crt-custom", legacyLines = false, saved = null))
    }

    @Test fun explicitCrtChoiceWinsOverThemeAndLegacyDefaults() {
        for (themeId in listOf("carbon", "amber-crt", "studio-1")) {
            for (legacy in listOf(true, false)) {
                assertTrue(CrtSettings.enabled(themeId, legacy, true))
                assertFalse(CrtSettings.enabled(themeId, legacy, false))
            }
        }
        assertEquals(2, CrtSettings.DEFAULT_LEVEL)
        assertEquals(1..3, CrtSettings.levels)
    }

    @Test fun controlAccentIsSavedByNameAndHasAVisibleFallback() {
        assertEquals(StudioAccent.Mint, StudioAccent.restore(null))
        assertEquals(StudioAccent.Mint, StudioAccent.restore("removed"))
        for (accent in StudioAccent.entries) {
            assertEquals(accent, StudioAccent.restore(accent.name))
            assertEquals(1f, accent.color.alpha, 0f)
        }
        assertEquals(StudioAccent.entries.size, StudioAccent.entries.distinctBy { it.color }.size)
    }

    @Test fun everyAccentKeepsDarkTextReadable() {
        val ink = androidx.compose.ui.graphics.Color(0xff080e19)
        fun contrast(c: androidx.compose.ui.graphics.Color) =
            org.nivoshell.penguinshell.ui.theme.ThemeContrast.ratio(ink, c)
        for (accent in StudioAccent.entries) assertTrue(accent.name, contrast(accent.color) >= 7.0)
        for (hue in AccentTone.hues) assertTrue(hue.toString(), contrast(AccentTone.custom(hue)) >= 6.5)
        for (dark in listOf(0xff000000, 0xff00114a, 0xff602030, 0xff888888))
            assertTrue(contrast(AccentTone.legible(androidx.compose.ui.graphics.Color(dark))) >= 7.0)
    }

    @Test fun findsTheDesktopByNameOrCommand() {
        for (q in listOf("xf", " XFCE ", "debian-ui", "debian xfce", "debian-xfce",
            "debian-ui start", "abrir escritorio", "volver a Xfce", "iniciar Linux",
            "interfaz grafica", "entorno gráfico")) {
            assertEquals(q, DesktopShortcut.Open, DesktopShortcut.find(q))
        }
    }

    @Test fun statusAndShutdownLeadToSettingsOnly() {
        for (q in listOf("debian-ui status", "debian-ui stop", "debian-ui --help",
            "estado de Debian", "cerrar xfce", "gestionar escritorio", "ayuda Linux")) {
            assertEquals(q, DesktopShortcut.Manage, DesktopShortcut.find(q))
        }
    }

    @Test fun ignoresUnrelatedSearchesAndShellExpressions() {
        for (q in listOf("", " ", "a", "---", "Firefox", "Linux Mint", "debian-ui; exit",
            "su -c debian-ui", "xfce | cat", "libreoffice", "debian-ui status && echo ok")) {
            assertNull(q, DesktopShortcut.find(q))
        }
    }
}
