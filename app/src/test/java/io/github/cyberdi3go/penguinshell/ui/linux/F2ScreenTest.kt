/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.ui.fake.FakeShellSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** rejilla VT, marcas 1049 y pantalla completa en el controlador. */
class F2ScreenTest {
    private val e = "\u001b"

 // ------------------------------------------------------------ VtScreen

    @Test fun printsWrapsAndMovesCursor() {
        val s = VtScreen(5, 3)
        s.feed("abcdefg")
        assertEquals("abcde", s.rowText(0))
        assertEquals("fg", s.rowText(1))
        s.feed("$e[3;2HX")
        assertEquals(" X", s.rowText(2))
        assertEquals(2, s.cursorRow); assertEquals(2, s.cursorCol)
        s.feed("\r\n") // última fila: hace scroll
        assertEquals("fg", s.rowText(0))
    }

    @Test fun eraseDisplayAndLine() {
        val s = VtScreen(4, 2)
        s.feed("abcdefgh")
        s.feed("$e[1;3H$e[K")
        assertEquals("ab", s.rowText(0))
        s.feed("$e[2J")
        assertEquals("", s.rowText(0)); assertEquals("", s.rowText(1))
        s.feed("$e[1;1Hwxyz$e[1;3H$e[1K")
        assertEquals("   z", s.rowText(0))
    }

    @Test fun sgrColorsInverseAndBold() {
        val s = VtScreen(6, 1)
        s.feed("$e[1;31;44ma$e[7mb$e[0mc$e[38;5;10md$e[92me")
        assertEquals(2, VtScreen.fg(s.attrAt(0, 0))); assertEquals(5, VtScreen.bg(s.attrAt(0, 0)))
        assertTrue(VtScreen.bold(s.attrAt(0, 0)))
        assertTrue(VtScreen.inverse(s.attrAt(0, 1)))
        assertEquals(0, s.attrAt(0, 2))
        assertEquals(11, VtScreen.fg(s.attrAt(0, 3)))
        assertEquals(11, VtScreen.fg(s.attrAt(0, 4)))
    }

    @Test fun scrollRegionInsertDeleteAndModes() {
        val s = VtScreen(3, 4)
        s.feed("1\r\n2\r\n3\r\n4")
        s.feed("$e[2;3r") // región filas 2-3
        s.feed("$e[3;1H\n") // LF en el borde inferior de la región
        assertEquals(listOf("1", "3", "", "4"), (0..3).map { s.rowText(it) })
        s.feed("$e[2;1H$e[L") // inserta línea en la región
        assertEquals(listOf("1", "", "3", "4"), (0..3).map { s.rowText(it) })
        s.feed("$e[?25l$e[?1h")
        assertFalse(s.cursorVisible); assertTrue(s.appCursorKeys)
        s.feed("$e]0;title\u0007$e(B")
        assertEquals("1", s.rowText(0))
    }

    @Test fun resizeKeepsContent() {
        val s = VtScreen(4, 2)
        s.feed("abcd")
        s.resize(2, 3)
        assertEquals(2, s.cols); assertEquals(3, s.rows)
        assertEquals("ab", s.rowText(0))
    }

 // ------------------------------------------------------------ AltScreenSplitter

    @Test fun splitsEnterAndExitEvenWhenCut() {
        val sp = AltScreenSplitter()
        val a = sp.feed("hi$e[?10")
        assertEquals(listOf(AltScreenSplitter.Part.Normal("hi")), a)
        val b = sp.feed("49hgrid$e[?1049")
        assertEquals(listOf(AltScreenSplitter.Part.Enter, AltScreenSplitter.Part.Alt("grid")), b)
        assertTrue(sp.inAlt)
        val c = sp.feed("l$ ")
        assertEquals(listOf(AltScreenSplitter.Part.Exit, AltScreenSplitter.Part.Normal("$ ")), c)
        assertEquals(listOf(AltScreenSplitter.Part.Normal("$e[1mx")), sp.feed("$e[1mx"))
    }

 // ------------------------------------------------------------ controlador

    private class Sink : LinuxSessionController.Sink {
        var screen: VtScreen? = null
        var screenCalls = 0
        val lines = mutableListOf<String>()
        override fun onOutput(chunk: LineChunk) { lines += chunk.completed }
        override fun onEnded(lastLine: String?) = Unit
        override fun onScreen(screen: VtScreen?) { this.screen = screen; screenCalls++ }
    }

    @Test fun controllerEntersAndLeavesFullScreen() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val session = FakeShellSession()
            val sink = Sink()
            val c = LinuxSessionController(session, scope, MutableStateFlow(80 to 24), sink, providerEcho = { true })
            c.start()
            c.enter("ls -la")
            assertNotNull(c.predict("ls"))
            session.emit("before\r\n$e[?1049h$e[2J$e[1;1Hnano")
            val scr = assertNotNullAndGet(sink.screen)
            assertEquals("nano", scr.rowText(0))
            assertEquals(listOf("before"), sink.lines)
            assertNull(c.predict("ls")) // sin predicción en pantalla completa
            c.resizeScreen(40, 10)
            assertEquals(40 to 10, session.sizes.last())
            assertEquals(40, sink.screen!!.cols) // se publica una copia nueva con el tamaño nuevo
            session.emit("$e[?1049l$ ")
            assertNull(sink.screen)
            assertNull(c.screen)
            assertEquals(80 to 24, session.sizes.last()) // vuelve al tamaño normal
            assertNotNull(c.predict("ls"))
        } finally {
            scope.cancel()
        }
    }

    private fun assertNotNullAndGet(s: VtScreen?): VtScreen { assertNotNull(s); return s!! }

    @Test fun arrowsUseApplicationModeWhenAsked() {
        assertEquals("\u001bOA", SessionKeys.arrow(SessionKeys.UP, appCursor = true))
        assertEquals("\u001b[A", SessionKeys.arrow(SessionKeys.UP, appCursor = false))
        assertEquals("\t", SessionKeys.arrow("\t", appCursor = true))
        assertEquals("\u001b", SessionKeys.arrow(SessionKeys.ESC, appCursor = true))
    }
}
