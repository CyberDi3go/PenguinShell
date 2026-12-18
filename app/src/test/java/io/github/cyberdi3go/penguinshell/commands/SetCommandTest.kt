/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import io.github.cyberdi3go.penguinshell.core.NameRules
import io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetCommandTest {
    private val base = TerminalSettings()

    private fun changed(key: String, v: String, from: TerminalSettings = base) =
        SetCommand.change(from, key, v) as SetCommand.Outcome.Changed

    private fun invalid(key: String, v: String) =
        assertTrue("$key=«$v» debería fallar", SetCommand.change(base, key, v) is SetCommand.Outcome.Invalid)

    @Test fun userYHostValidos() {
 // "user" es el valor por defecto: para probar un cambio se usa un nombre distinto.
        assertEquals("alex", changed("user", "alex").next.user)
        assertEquals("mobile", changed("host", "mobile").next.host)
        assertEquals("User_1.x-y", changed("user", "User_1.x-y").next.user)
        assertEquals("a".repeat(32), changed("host", "a".repeat(32)).next.host)
        val c = changed("user", "alex")
        assertEquals("user", c.before)
        assertEquals("alex", c.after)
    }

    @Test fun userYHostInvalidos() {
        for (k in listOf("user", "host")) {
            invalid(k, "")
            invalid(k, "   ")
            invalid(k, "a".repeat(if (k == "host") 64 else 33)) // hostname hasta 63 (RFC 1123)
            invalid(k, "al ex")
            invalid(k, "a/b")
            invalid(k, "a;rm")
            invalid(k, "alexö")
            invalid(k, "ñandú")
            invalid(k, "\uD83D\uDE80")
            invalid(k, "-user")
            invalid(k, ".user")
            invalid(k, "\$HOME")
        }
    }

    @Test fun nameRulesDirecto() {
        assertNull(NameRules.reject("mobile"))
        assertNotNull(NameRules.reject(""))
        assertNotNull(NameRules.reject("x".repeat(33)))
        assertNotNull(NameRules.reject("-x"))
        assertNotNull(NameRules.reject("a b"))
    }

    @Test fun otrasClaves() {
        val h = changed("header", "on")
        assertTrue(h.next.showHeader)
        assertEquals("off", h.before)
        assertEquals("on", h.after)
        assertTrue(SetCommand.change(base, "header", "off") is SetCommand.Outcome.Same)
        assertEquals(false, changed("hint", "off").next.showHint)
        assertEquals("corto", changed("prompt", "corto").next.promptStyle)
        assertEquals("toxic", changed("theme", "TOXIC").next.themeId)
        assertEquals("toxic", changed("theme", "volt-oled").next.themeId) // el OLED antiguo cae en el nuevo
        assertEquals("green-crt", changed("theme", "phosphor").next.themeId) // renombrado
        assertEquals("amber-crt", changed("theme", "ambar").next.themeId)
        assertTrue(SetCommand.change(base, "theme", "minimal") is SetCommand.Outcome.Same) // minimal → carbon (actual)
        assertTrue(SetCommand.change(base, "theme", "nord") is SetCommand.Outcome.Same) // retirado → carbon
        assertEquals(18f, changed("font", "18").next.fontSizeSp, 0f)
        invalid("header", "quizá")
        invalid("prompt", "rojo")
        invalid("theme", "no-existe")
        invalid("font", "7")
        invalid("font", "41")
        invalid("font", "9")
        invalid("font", "29")
        assertEquals(10f, changed("font", "10").next.fontSizeSp, 0f)
        assertEquals(28f, changed("font", "28").next.fontSizeSp, 0f)
        assertEquals(false, changed("wrap", "off").next.wrap)
        invalid("wrap", "quizá")
        assertEquals(false, changed("anim", "off").next.anim)
        invalid("anim", "rápido")
        invalid("notifications", "on")
        assertTrue(SetCommand.change(base, "notifications", "off") is SetCommand.Outcome.Same)
        assertEquals(false, SettingsStoreImpl.sanitize(base.copy(showNotifications = true)).showNotifications)
        invalid("font", "NaN")
        invalid("nope", "on")
    }

    @Test fun defaultDeshace() {
        val custom = base.copy(showHeader = true, user = "alex", promptStyle = "corto")
        assertEquals(false, changed("header", "default", custom).next.showHeader)
        assertEquals("user", changed("user", "default", custom).next.user)
        assertEquals("largo", changed("prompt", "default", custom).next.promptStyle)
    }
}
