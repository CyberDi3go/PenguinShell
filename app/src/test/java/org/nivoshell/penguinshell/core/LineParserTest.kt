/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineParserTest {
    private val builtins = setOf(
        "echo", "help", "home", "salir", "exit", "android", "launcher", "exitlauncher", "calc",
    )
    private fun parse(line: String, aliases: Map<String, String> = emptyMap()) =
        LineParser.parse(line, isBuiltin = { it in builtins }, resolveAlias = aliases::get)

    @Test fun comandoSimple() {
        val r = parse("echo hola") as LineParser.Result.Ok
        assertEquals("echo", r.name)
        assertEquals(listOf("hola"), r.args)
    }

    @Test fun vacio() {
        assertEquals(LineParser.Result.Empty, parse("   "))
    }

    @Test fun comillasSinCerrar() {
        val r = parse("echo \"hola") as LineParser.Result.Fail
        assertEquals("comillas sin cerrar", r.message)
    }

    @Test fun comillasYEspacios() {
        val r = parse("  echo   \"hola mundo\"  extra") as LineParser.Result.Ok
        assertEquals("echo", r.name)
        assertEquals(listOf("hola mundo", "extra"), r.args)
    }

    @Test fun lineaDemasiadoLarga() {
        val r = parse("x".repeat(LineParser.MAX_LINE + 1)) as LineParser.Result.Fail
        assertEquals("la línea es demasiado larga", r.message)
    }

    @Test fun aliasSimple() {
        val r = parse("yt video", mapOf("yt" to "echo open")) as LineParser.Result.Ok
        assertEquals("echo", r.name)
        assertEquals(listOf("open", "video"), r.args)
    }

    @Test fun aliasVacio() {
        val r = parse("z", mapOf("z" to "   ")) as LineParser.Result.Fail
        assertEquals("z: alias vacío", r.message)
    }

    @Test fun bucleDeAlias() {
        val r = parse("a", mapOf("a" to "b", "b" to "a")) as LineParser.Result.Fail
        assertTrue(r.message.contains("se llama a sí mismo"))
    }

    @Test fun profundidadExactaCinco() {
        val okAliases = mapOf(
            "a0" to "a1", "a1" to "a2", "a2" to "a3", "a3" to "a4", "a4" to "echo hola",
        )
        val ok = parse("a0", okAliases) as LineParser.Result.Ok
        assertEquals("echo", ok.name)
        assertEquals(listOf("hola"), ok.args)

        val tooLong = mapOf(
            "a0" to "a1", "a1" to "a2", "a2" to "a3", "a3" to "a4", "a4" to "a5", "a5" to "echo",
        )
        val fail = parse("a0", tooLong) as LineParser.Result.Fail
        assertTrue(fail.message.contains("cadena de alias"))
    }

    @Test fun noTapaComandoInterno() {
        val r = parse("echo hola", mapOf("echo" to "help")) as LineParser.Result.Ok
        assertEquals("echo", r.name)
        assertEquals(listOf("hola"), r.args)
    }

    @Test fun noTapaHomeSalirExit() {
        val aliases = mapOf(
            "home" to "echo pwned",
            "salir" to "echo pwned",
            "exit" to "echo pwned",
        )
        for (name in listOf("home", "salir", "exit")) {
            val r = parse(name, aliases) as LineParser.Result.Ok
            assertEquals(name, r.name)
            assertTrue(r.args.isEmpty())
        }
    }
}
