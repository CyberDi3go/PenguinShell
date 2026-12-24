/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class Batch128Test {
    private val z = ZonedDateTime.of(2026, 3, 5, 14, 7, 9, 0, ZoneOffset.UTC)

    @Test fun dateFormat() {
        assertEquals("2026-03-05", DateCommand.format(z, "%Y-%m-%d"))
        assertEquals("2026-03-05 14:07:09", DateCommand.format(z, "%F %T"))
        assertEquals("5 jueves marzo", DateCommand.format(z, "%e %A %B"))
        assertEquals("064 4 10", DateCommand.format(z, "%j %u %V"))
        assertEquals("02 PM", DateCommand.format(z, "%I %p"))
        assertEquals(z.toEpochSecond().toString(), DateCommand.format(z, "%s"))
        assertEquals("100% %q x%", DateCommand.format(z, "100%% %q x%"))
        assertEquals("a\nb", DateCommand.format(z, "a%nb"))
    }

    @Test fun seq() {
        assertEquals(listOf("1", "2", "3"), SeqCommand.generate(listOf("3")).getOrThrow())
        assertEquals(listOf("10", "8", "6"), SeqCommand.generate(listOf("10", "-2", "6")).getOrThrow())
        assertEquals(listOf("0", "0.5", "1"), SeqCommand.generate(listOf("0", "0,5", "1")).getOrThrow())
        assertEquals(emptyList<String>(), SeqCommand.generate(listOf("5", "1")).getOrThrow())
        assertTrue(SeqCommand.generate(listOf("1", "0", "5")).isFailure)
        assertTrue(SeqCommand.generate(listOf("x")).isFailure)
        assertTrue(SeqCommand.generate(emptyList()).isFailure)
        assertTrue(SeqCommand.generate(listOf("1000000")).isFailure)
        assertEquals(10_000, SeqCommand.generate(listOf("10000")).getOrThrow().size)
    }

    @Test fun timerStatus() {
        assertEquals("No hay ninguna cuenta atrás.", TimerCommand.status(0, "", 1000))
        assertEquals("Cuenta atrás terminada: x", TimerCommand.status(5000, "x", 6000))
        assertEquals("Cuenta atrás terminada.", TimerCommand.status(5000, "", 5000))
        assertEquals("No hay ninguna cuenta atrás.", TimerCommand.status(5000, "x", 5000 + 86_400_000))
        assertEquals("Faltan 1:05 (tea)", TimerCommand.status(66_000, "tea", 1000))
        assertEquals("Faltan 1:00:00", TimerCommand.status(3_600_000, "", 0))
        assertEquals("timer 5m 'pasta al dente'", TimerCommand.retryLine(listOf("5m", "pasta al dente")))
    }

    @Test fun calcNuevo() {
        fun e(s: String) = CalcCommand.evaluate(s)
        assertEquals(120.0, e("5!"), 1e-9)
        assertEquals(-6.0, e("-3!"), 1e-9)
        assertEquals(1.0, e("0!"), 1e-9)
        assertEquals(260.0, e("0xff + 0b101"), 1e-9)
        assertEquals(3.0, e("log2(8)"), 1e-9)
        assertEquals(180.0, e("deg(pi)"), 1e-9)
        assertEquals(0.5, e("sin(rad(30))"), 1e-9)
        assertEquals(2 * Math.PI, e("tau"), 1e-9)
        assertEquals(3.0, e("cbrt(27)"), 1e-9)
        assertEquals(-1.0, e("sign(-4)"), 1e-9)
        for (bad in listOf("2.5!", "171!", "(-1)!", "0x", "0xFFFFFFFFFFFFFFFFFF", "log3(2)")) {
            try { e(bad); fail("se esperaba error: $bad") } catch (_: IllegalArgumentException) {}
        }
    }
}
