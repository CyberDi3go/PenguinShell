/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** nano se cerraba al abrirse (la `rows` medida tapaba a `screen.rows` y se salía de rango). */
class R22NanoCrashTest {
    private val e = "\u001B"

 /** Arranque típico de nano con TERM=xterm-256color (smcup, región de scroll, modo aplicación, cabecera y ayuda). */
    private val nanoStart = buildString {
        append("$e[?1049h$e[22;0;0t$e[1;24r$e(B$e[m$e[4l$e[?7h$e[39;49m$e[?1h$e=$e[?1h$e=")
        append("$e[39;49m$e[H$e[2J$e[1;1H$e[7m  GNU nano 7.2   New Buffer  $e[K$e[m")
        append("$e[22;1H$e[7m^G$e[m Help$e[22;17H$e[7m^O$e[m Write Out$e[23;1H$e[7m^X$e[m Exit")
        append("$e[2;1H$e[?12l$e[?25h")
    }

    private fun rowsOf(s: VtScreen): List<String> = s.mapRows { s.rowText(it) }

    @Test fun snapshotHasExactlyTheGridRowsNotTheViewRows() {
        val s = VtScreen(80, 24)
        s.feed(nanoStart)
        assertEquals(24, rowsOf(s).size)
        assertTrue(rowsOf(s)[0].contains("GNU nano"))
 // La vista mide 60 filas pero la rejilla sigue en 24: antes se leían 60 y reventaba.
        val viewRows = 60
        val old = runCatching { (0 until viewRows).map { s.attrAt(it, 0) } }
        assertTrue(old.isFailure)
        assertEquals(24, s.mapRows { s.attrAt(it, 0) }.size)
    }

    @Test fun resizeInAltScreenKeepsSnapshotValid() {
        val s = VtScreen(80, 24)
        s.feed(nanoStart)
        for ((c, r) in listOf(40 to 60, 90 to 10, 80 to 24, 20 to 5)) {
            s.resize(c, r)
            s.feed("$e[H$e[2J$e[1;1Hhello")
            val rows = rowsOf(s)
            assertEquals(r.coerceAtLeast(VtScreen.MIN), rows.size)
            assertEquals(s.rows, rows.size)
        }
    }

    @Test fun controllerEnterThenResizeThenRedrawDoesNotThrow() {
        val sp = AltScreenSplitter()
        var screen: VtScreen? = null
        for (part in sp.feed(nanoStart)) when (part) {
            AltScreenSplitter.Part.Enter -> screen = VtScreen(80, 24)
            is AltScreenSplitter.Part.Alt -> screen!!.feed(part.text)
            else -> Unit
        }
        val s = screen!!
        s.resize(50, 40)
        s.feed("$e[1;1H$e[Kx")
        assertEquals(40, rowsOf(s).size)
        assertTrue(sp.feed("$e[?1049l").contains(AltScreenSplitter.Part.Exit))
    }

    @Test fun fastConcurrentOutputResizeAndDrawNeverThrows() {
        val s = VtScreen(80, 24)
        val err = AtomicReference<Throwable?>(null)
        val stop = java.util.concurrent.atomic.AtomicBoolean(false)
        val writer = thread {
            runCatching { var i = 0; while (!stop.get()) { s.feed(nanoStart); s.feed("$e[${i % 20 + 1};1Hline $i$e[K"); i++ } }
                .onFailure { err.set(it) }
        }
        val resizer = thread {
            runCatching { var i = 0; while (!stop.get()) { s.resize(20 + i % 80, 5 + i % 50); i++ } }
                .onFailure { err.set(it) }
        }
        val reader = thread {
            runCatching { while (!stop.get()) { val r = rowsOf(s); assertTrue(r.isNotEmpty()) } }
                .onFailure { err.set(it) }
        }
        Thread.sleep(400)
        stop.set(true)
        writer.join(); resizer.join(); reader.join()
        assertNull(err.get()?.toString(), err.get())
    }
}
