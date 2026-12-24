/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AliasRulesTest {
    private val registry = CommandsBootstrap.buildRegistry()
    private val isBuiltin: (String) -> Boolean = { registry.find(it) != null }

    @Test fun noTapaSalidasNiBuiltins() {
        for (n in listOf("exit", "home", "salir", "android", "launcher", "exitlauncher", "panic", "panico", "set", "config", "palette", "help", "clear")) {
            assertNotNull(n, AliasRules.reject(n, "open youtube", isBuiltin, emptyMap()))
            // Aunque no se pase el registro, las salidas siguen reservadas.
            if (n in listOf("exit", "home", "salir", "android", "panic")) {
                assertNotNull(n, AliasRules.reject(n, "open youtube", { false }, emptyMap()))
            }
        }
    }

    @Test fun validos() {
        assertNull(AliasRules.reject("yt", "open youtube", isBuiltin, emptyMap()))
        assertNull(AliasRules.reject("m", "yt", isBuiltin, mapOf("yt" to "open youtube")))
    }

    @Test fun recursivoYCiclos() {
        assertTrue(AliasRules.reject("yo", "yo --x", isBuiltin, emptyMap())!!.contains("no puede llamarse a sí mismo"))
        assertNotNull(AliasRules.reject("a", "b", isBuiltin, mapOf("b" to "a")))
        assertNotNull(AliasRules.reject("a", "b", isBuiltin, mapOf("b" to "c", "c" to "a")))
        val deep = (1..10).associate { "x$it" to "x${it + 1}" }
        assertNotNull(AliasRules.reject("top", "x1", isBuiltin, deep))
    }

    @Test fun noSaltaLaConfirmacion() {
        assertNotNull(AliasRules.reject("ok", "config apply", isBuiltin, emptyMap()))
        assertNotNull(AliasRules.reject("ok", "x", isBuiltin, mapOf("x" to "CONFIG Apply")))
        assertNotNull(AliasRules.reject("x", "echo 'hola", isBuiltin, emptyMap()))
        assertNotNull(AliasRules.reject("x", "   ", isBuiltin, emptyMap()))
    }

    @Test fun cicloEnTiempoDeEjecucionSeCorta() {
        // Aunque llegue un ciclo desde el disco (versiones antiguas), LineParser lo corta.
        val aliases = mapOf("a" to "b", "b" to "a")
        val r = LineParser.parse("a", isBuiltin, aliases::get)
        assertTrue(r is LineParser.Result.Fail)
    }
}
