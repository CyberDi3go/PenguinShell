/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextLayoutTest {
    private val long = "Lista las aplicaciones instaladas con icono de lanzador y su paquete"

    @Test fun sinAnchoNoParte() {
        assertEquals(listOf(long), TextLayout.wrap(long, 0))
    }

    @Test fun ningunaLineaPasaDelAncho() {
        for (c in listOf(20, 28, 41, 47, 60)) {
            val out = TextLayout.row("apps", long, 10, c) + TextLayout.wrap(long, c, "  ")
            assertTrue("ancho $c", out.all { it.length <= c })
            // No se pierde ninguna palabra.
            val words = out.joinToString(" ").split(Regex(" +")).filter { it.isNotEmpty() }
            assertTrue(words.containsAll(long.split(" ")))
        }
    }

    @Test fun sangriaColgante() {
        val out = TextLayout.row("apps", long, 10, 41)
        assertTrue(out.size > 1)
        assertTrue(out[0].startsWith("  apps        Lista"))
        assertTrue(out.drop(1).all { it.startsWith(" ".repeat(14)) && it[14] != ' ' })
    }

    @Test fun estrechoVaDebajo() {
        val out = TextLayout.row("YouTube Music", "com.google.android.apps.youtube.music", 10, 24)
        assertEquals("  YouTube Music", out[0])
        assertTrue(out.drop(1).all { it.startsWith("      ") && it.length <= 24 })
    }

    @Test fun nombreLargoNoSeRecorta() {
        val out = TextLayout.row("defaulthomeapp", "algo", 8, 60)
        assertEquals("  defaulthomeapp", out[0])
        assertEquals("      algo", out[1])
    }

    @Test fun palabraEnormeSeCorta() {
        val out = TextLayout.wrap("x".repeat(50), 20)
        assertTrue(out.all { it.length <= 20 })
        assertEquals(50, out.joinToString("").length)
    }
}
