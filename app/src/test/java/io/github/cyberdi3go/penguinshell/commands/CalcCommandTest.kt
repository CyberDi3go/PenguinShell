/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.abs

class CalcCommandTest {
    private fun eval(s: String) = CalcCommand.evaluate(s)
    private fun err(s: String): String = try {
        eval(s)
        fail("se esperaba error para «$s»")
        ""
    } catch (e: IllegalArgumentException) {
        e.message ?: ""
    }

    @Test fun aritmetica() {
        assertEquals(14.0, eval("2*(3+4)"), 1e-9)
        assertEquals(98.0, eval("2*(3+4)^2"), 1e-9)
        assertEquals(5.0, eval("10 / 2"), 1e-9)
    }

    @Test fun constantesYFunciones() {
        assertTrue(abs(eval("2*pi") - 2 * Math.PI) < 1e-9)
        assertTrue(abs(eval("sqrt(4)") - 2.0) < 1e-9)
        assertEquals(3.0, eval("abs(-3)"), 1e-9)
    }

    @Test fun divisionPorCero() {
        assertEquals("division by zero", err("1/0"))
        assertEquals("division by zero", err("8 % 0"))
    }

    @Test fun parentesisSinCerrar() {
        assertTrue(err(" (1+2 ").contains(")"))
    }

    @Test fun simboloInesperado() {
        assertTrue(err("2 +").contains("incomplete") || err("2 $") != "")
        assertTrue(err("2 $").contains("unexpected"))
    }

    @Test fun desbordamiento() {
        assertEquals("overflow", err("1e308 * 10"))
        assertTrue(err("1e999") == "invalid number" || err("1e999") == "overflow")
    }

    @Test fun raizNegativa() {
        assertEquals("not a number", err("sqrt(-1)"))
    }

    @Test fun demasiadoAnidado() {
        val expr = "(".repeat(80) + "1" + ")".repeat(80)
        assertEquals("nesting too deep", err(expr))
    }

    @Test fun demasiadosSignos() {
        assertEquals("nesting too deep", err("-".repeat(80) + "1"))
    }

    @Test fun demasiadoLarga() {
        assertEquals("expression is too long", err("1+" + "1+".repeat(300) + "1"))
    }

    @Test fun formatoEntero() {
        assertEquals("14", CalcCommand.format(14.0))
    }
}
