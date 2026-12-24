// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.core.AppMatcher.App

class MobileStartTest {
    @Test fun startModesKeepBothOlderChoicesAndFallBackToTerminal() {
        for (mode in StartMode.entries) {
            assertEquals(mode, StartMode.decode(true, mode.token))
            assertEquals(StartMode.TERMINAL, StartMode.decode(false, mode.token))
        }
        assertEquals(StartMode.XFCE, StartMode.decode(true, "xfce"))
        for (token in listOf(null, "móvil", "mobile ", "unknown", "xfce stop"))
            assertEquals(StartMode.TERMINAL, StartMode.decode(true, token))
    }

    @Test fun commandIsStandaloneAndCannotConsumeAdjacentInput() {
        for (s in listOf("movil", " MÓVIL ", "oled", "interfaz movil", "interfaz\tMóvil"))
            assertTrue(s, StartMode.isMobileCommand(s))
        for (s in listOf("", "movil\n", "movil ; echo", "interfaz", "oled x", "echo movil",
            "móvil | cat", "movil && xfce", "movil\u0000", "movil" + " ".repeat(100)))
            assertFalse(s, StartMode.isMobileCommand(s))
    }

    @Test fun preferencesCanBeFoundWithoutAccentsOrDuplicateStartupControls() {
        for (s in listOf("movil", "TÁCTIL", "OLED", "aplicaciones ocultas", "iconos flotantes")) {
            assertFalse(s, StudioStart.matches(s))
            val result = StudioSearch.results(s, true, null).single()
            if (s == "aplicaciones ocultas") assertEquals(StudioSection.Hidden, result.section)
            else assertEquals(s, if (s == "OLED" || s == "iconos flotantes") StudioPage.Look else StudioPage.Mobile, result.page)
        }
        assertTrue(StudioStart.matches("abrir movil"))
    }

    @Test fun workAndPersonalIconsStaySeparateAndCannotBeReplacedByALabel() {
        val personal = App("Mail", "local.mail")
        val work = App("Mail (work)", "local.mail@13")
        val second = App("Inbox", "local.mail/local.mail.Inbox@13")
        val catalog = VisibleAppIndex(listOf(personal, work, second))
        val pins = catalog.toggleMobile(second, catalog.toggleMobile(work, listOf("Mail")))
        assertEquals(listOf(personal, work, second), catalog.favorites(pins))
        assertEquals(listOf("Mail", second.packageName), catalog.toggleMobile(work, pins))
        val renamed = App("Buzón", second.packageName)
        val changed = VisibleAppIndex(listOf(renamed, App(work.packageName, "other.mail")))
        assertEquals(listOf(renamed), changed.favorites(pins))
        assertEquals(pins, changed.toggleMobile(personal, pins))
    }

    @Test fun mobilePinsRespectCapacityAndNeverRewriteOtherFavorites() {
        val app = App("Camera", "app.camera")
        val catalog = VisibleAppIndex(listOf(app))
        val full = List(FavoriteValidator.MAX_COUNT) { "old $it" }
        assertEquals(full, catalog.toggleMobile(app, full))
        assertEquals(full, catalog.toggleMobile(app, full + listOf("Camera", "app.camera")))
        assertEquals(listOf(app.packageName), catalog.toggleMobile(app, emptyList()))
        assertEquals(emptyList<String>(), catalog.toggleMobile(app, listOf("Camera")))
    }
}
