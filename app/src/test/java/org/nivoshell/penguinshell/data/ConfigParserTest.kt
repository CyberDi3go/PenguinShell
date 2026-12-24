/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.data

import org.nivoshell.penguinshell.api.TerminalSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigParserTest {
    private val builtins = setOf("home", "salir", "exit", "android", "launcher", "exitlauncher", "open", "echo", "config", "set")

    private fun ok(text: String, aliases: Map<String, String> = emptyMap()) =
        (ConfigParser.parse(text, builtins::contains, aliases) as? ConfigParser.Result.Ok)?.parsed
            ?: error("debería ser válido: ${ConfigParser.parse(text, builtins::contains, aliases)}")

    private fun fail(text: String, aliases: Map<String, String> = emptyMap()): List<String> {
        val r = ConfigParser.parse(text, builtins::contains, aliases)
        assertTrue("debería fallar: $r", r is ConfigParser.Result.Fail)
        return (r as ConfigParser.Result.Fail).errors
    }

    @Test fun valido() {
        val p = ok("user = user\nhost=mobile\nheader = on\nfav = Maps\nfav = \"Signal\"\nalias.yt = open youtube\n")
        assertEquals(mapOf("user" to "user", "host" to "mobile", "header" to "on"), p.settings)
        assertEquals(listOf("Maps", "Signal"), p.favorites)
        assertEquals(mapOf("yt" to "open youtube"), p.aliases)
        val s = p.applyTo(TerminalSettings())
        assertEquals("user", s.user)
        assertTrue(s.showHeader)
    }

    @Test fun vacioYComentarios() {
        assertTrue(ok("").isEmpty)
        assertTrue(ok("\n\n   \n").isEmpty)
        val p = ok("# comentario\n   # otro\nuser = user # esto no es comentario?\n".replace(" # esto no es comentario?", ""))
        assertEquals("user", p.settings["user"])
    }

    @Test fun bomYCrlf() {
        val p = ok("\uFEFFuser = user\r\nheader = on\r\n")
        assertEquals("user", p.settings["user"])
        assertEquals("on", p.settings["header"])
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "host = mobile\r\n".toByteArray()
        val r = ConfigParser.parse(bytes) as ConfigParser.Result.Ok
        assertEquals("mobile", r.parsed.settings["host"])
        assertEquals("on", ok("hint = off\rheader = on").settings["header"])
    }

    @Test fun malformado() {
        assertTrue(fail("esto no tiene igual")[0].startsWith("línea 1:"))
        assertTrue(fail("user = user\n= valor")[0].startsWith("línea 2:"))
        assertTrue(fail("user = a\u0007b").isNotEmpty())
        // No es UTF-8
        val r = ConfigParser.parse(byteArrayOf(0xC3.toByte(), 0x28, 0xFF.toByte()))
        assertTrue(r is ConfigParser.Result.Fail)
    }

    @Test fun enorme() {
        val big = "# " + "x".repeat(ConfigParser.MAX_BYTES)
        assertTrue(fail(big)[0].contains("grande"))
        assertTrue(ConfigParser.parse(ByteArray(ConfigParser.MAX_BYTES + 1) { 'a'.code.toByte() }) is ConfigParser.Result.Fail)
        val many = (1..ConfigParser.MAX_LINES + 1).joinToString("\n") { "# $it" }
        assertTrue(fail(many)[0].contains("líneas"))
        // Justo en el límite de líneas, con salto final: vale.
        ok((1..ConfigParser.MAX_LINES).joinToString("\n") { "# $it" } + "\n")
    }

    @Test fun clavesDesconocidas() {
        val e = fail("user = user\nrm = -rf\n")
        assertEquals(1, e.size)
        assertTrue(e[0], e[0].startsWith("línea 2:") && e[0].contains("desconocida"))
    }

    @Test fun valoresInvalidos() {
        val e = fail("user = al ex\nheader = quizá\nfont = 99\ntheme = rosa\nprompt = x\nhost = a;b\n")
        assertEquals(6, e.size)
        assertTrue(e[1].startsWith("línea 2:"))
        assertTrue(fail("user = a\nuser = b")[0].contains("repetida"))
    }

    @Test fun nadaSeEjecutaYTodoONada() {
        // Un error en cualquier línea rechaza el archivo entero.
        val r = ConfigParser.parse("user = user\nheader = on\nbad = 1", builtins::contains)
        assertTrue(r is ConfigParser.Result.Fail)
        // Un valor con aspecto de orden es solo texto.
        assertTrue(fail("user = \$(reboot)").isNotEmpty())
    }

    @Test fun aliasQueTapaSalidas() {
        for (n in listOf("exit", "home", "salir", "android", "launcher", "exitlauncher", "panico", "panic")) {
            val e = fail("alias.$n = open youtube")
            assertTrue(e[0], e[0].startsWith("línea 1:"))
        }
        // También un builtin normal.
        assertTrue(fail("alias.echo = open maps").isNotEmpty())
    }

    @Test fun aliasRecursivoYCiclo() {
        assertTrue(fail("alias.yo = yo")[0].contains("no puede llamarse a sí mismo"))
        assertTrue(fail("alias.a = b\nalias.b = a").isNotEmpty())
        // Ciclo con un alias que ya existe.
        assertTrue(fail("alias.b = a x", aliases = mapOf("a" to "b")).isNotEmpty())
        assertTrue(fail("alias.ok = config apply")[0].contains("config apply"))
        assertTrue(fail("alias.x = y", aliases = mapOf("y" to "config apply")).isNotEmpty())
    }

    @Test fun idaYVuelta() {
        val s = TerminalSettings(user = "user", host = "mobile", showHeader = true, favorites = listOf("Maps", "Signal"), fontSizeSp = 16.5f)
        val aliases = mapOf("yt" to "open youtube", "m" to "open maps")
        val text = ConfigParser.render(s, aliases)
        val p = ok(text)
        assertEquals(s, SettingsStoreImpl.sanitize(p.applyTo(TerminalSettings())))
        assertEquals(aliases, p.aliases)
        assertNull(ConfigDiff.plan(s, aliases, p).lines.firstOrNull())
    }

    @Test fun diff() {
        val cur = TerminalSettings()
        val p = ok("header = on\nuser = alex\nalias.yt = open youtube\nfav = Maps")
        val plan = ConfigDiff.plan(cur, mapOf("yt" to "open yt"), p)
        assertTrue(plan.lines.contains("header: off → on"))
        assertTrue(plan.lines.contains("user: user → alex"))
        assertTrue(plan.lines.contains("alias yt: open yt → open youtube"))
        assertTrue(plan.lines.any { it.startsWith("fav:") })
        assertEquals(4, plan.lines.size)
    }

    /** An update that drops or narrows an option must never reset everything else. */
    @Test fun loGuardadoConservaTodoLoQueSeEntiende() {
        val s = TerminalSettings(user = "ana", host = "mobile", fontSizeSp = 17f, favorites = listOf("Maps"))
        val saved = ConfigParser.render(s) + "\nnot-a-key = on\ntheme = no-existe\nfont\n"
        assertTrue(ConfigParser.parse(saved) is ConfigParser.Result.Fail)
        val stored = ConfigParser.parseStored(saved.toByteArray())!!
        assertEquals(s, SettingsStoreImpl.sanitize(stored.parsed.applyTo(TerminalSettings())))
        assertEquals(3, stored.skipped.size)
        for (unreadable in listOf("esto no es nada", "x = 1\ny = 2", "user = ana\n".repeat(ConfigParser.MAX_LINES + 1)))
            assertNull(unreadable.take(30), ConfigParser.parseStored(unreadable))
        assertNull(ConfigParser.parseStored(byteArrayOf(0xC3.toByte(), 0x28)))
        assertEquals(TerminalSettings(), ConfigParser.parseStored("")!!.parsed.applyTo(TerminalSettings()))
    }

    /** `collision-sound` left the app after build 53. Files saved until then still have it. */
    @Test fun unaClaveRetiradaNoMolestaEnNingunSitio() {
        val text = "collision-sound = on\nuser = ana"
        assertEquals("ana", ok(text).applyTo(TerminalSettings()).user)
        assertEquals(emptyList<String>(), ConfigParser.parseStored(text)!!.skipped)
        for (key in ConfigSchema.KEYS) assertFalse(key.name, ConfigSchema.retired(key.name))
    }
}
