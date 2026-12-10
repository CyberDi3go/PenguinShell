/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.ui.fake.FakeShellSession
import io.github.cyberdi3go.penguinshell.ui.terminal.ExtraKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.0.0-alpha1 (UI): sesión Linux en la terminal: teclas, filtro ANSI, líneas y fin de sesión. */
class LinuxSessionTest {

 // ------------------------------------------------------------ teclas → bytes

    @Test fun extraKeysMapToSequences() {
        assertEquals("\u001b", SessionKeys.forKey(ExtraKey.ESC))
        assertEquals("\t", SessionKeys.forKey(ExtraKey.TAB))
        assertEquals("\u001b[A", SessionKeys.forKey(ExtraKey.UP))
        assertEquals("\u001b[B", SessionKeys.forKey(ExtraKey.DOWN))
        assertEquals("\u001b[C", SessionKeys.forKey(ExtraKey.RIGHT))
        assertEquals("\u001b[D", SessionKeys.forKey(ExtraKey.LEFT))
        assertNull(SessionKeys.forKey(ExtraKey.CTRL))
        assertNull(SessionKeys.forKey(ExtraKey.PIPE))
        assertEquals("\n", SessionKeys.ENTER)
    }

    @Test fun ctrlLetterIsControlChar() {
        assertEquals("\u0003", SessionKeys.ctrl('c'))
        assertEquals("\u0003", SessionKeys.ctrl('C'))
        assertEquals("\u0004", SessionKeys.ctrl('d'))
        assertEquals("\u001a", SessionKeys.ctrl('z'))
        assertEquals("\u000c", SessionKeys.ctrl('l'))
        assertEquals("\u001b", SessionKeys.ctrl('['))
        assertNull(SessionKeys.ctrl('1'))
        assertNull(SessionKeys.ctrl('ñ'))
    }

 // ------------------------------------------------------------ filtro ANSI

    @Test fun stripsCsiOscAndCharset() {
        assertEquals("red plain", AnsiStripper.strip("\u001b[1;31mred\u001b[0m plain"))
        assertEquals("ok", AnsiStripper.strip("\u001b]0;title\u0007ok"))
        assertEquals("ok", AnsiStripper.strip("\u001b]8;;https://x\u001b\\ok"))
        assertEquals("ab", AnsiStripper.strip("a\u001b(Bb"))
        assertEquals("ab", AnsiStripper.strip("a\u001b7\u001b=\u001b#8b"))
        assertEquals("ab", AnsiStripper.strip("a\u001b[?2004h\u001b[?25lb"))
        assertEquals("ab", AnsiStripper.strip("a\u009b2Kb"))
        assertEquals("a\r\n\tb\b", AnsiStripper.strip("a\r\n\tb\b\u0007\u000e"))
        assertEquals("ñ €  日本", AnsiStripper.strip("ñ € \u001b[32m 日本\u001b[m"))
    }

    @Test fun stripsSequencesSplitAcrossChunks() {
        val s = AnsiStripper()
        val out = s.feed("x\u001b") + s.feed("[3") + s.feed("1m") + s.feed("y\u001b]0;ti") + s.feed("tle\u001b") + s.feed("\\z")
        assertEquals("xyz", out)
        val t = AnsiStripper()
        assertEquals("ab", t.feed("a\u001b(") + t.feed("0b"))
    }

    @Test fun markersOnlyWhenAsked() {
        assertEquals("ab", AnsiStripper.strip("a\u001b[Kb\u001b[2J"))
        val m = AnsiStripper(markers = true)
        assertEquals("a${AnsiStripper.ERASE_EOL}b${AnsiStripper.CLEAR_SCREEN}", m.feed("a\u001b[Kb\u001b[2J"))
        assertEquals(AnsiStripper.ERASE_BOL.toString(), m.feed("\u001b[1K\u001b[H")) // 1K se aplica; H se ignora
    }

 // ------------------------------------------------------------ líneas

    @Test fun assemblerHandlesNewlineCrAndBackspace() {
        val a = SessionLineAssembler()
        val c = a.feed("one\r\ntwo\nthr")
        assertEquals(listOf("one", "two"), c.completed)
        assertEquals("thr", c.current)
        assertEquals("three", a.feed("ee").current)
 // Barra de progreso: \r sobrescribe.
        assertEquals("100%e", a.feed("\r 50%\r100%").current)
        val b = SessionLineAssembler()
        assertEquals("abc", b.feed("abc\b").current)
        assertEquals("ab", b.feed(AnsiStripper.ERASE_EOL.toString()).current)
        assertEquals("a\tb".replace("\t", " ".repeat(7)), SessionLineAssembler().feed("a\tb").current)
    }

 /** salida real de bash 5 al recorrer el historial con una línea de más de 80 columnas. */
    @Test fun readlineHistoryOnWrappedLineDoesNotDuplicatePrompt() {
        val st = AnsiStripper(markers = true)
        val a = SessionLineAssembler()
        val p = "\u001b[1;32mroot@localhost\u001b[0m:/tmp# "
        val shown = "root@localhost:/tmp# "
        val long = "echo " + "x".repeat(70)
        assertEquals(shown, a.feed(st.feed(p)).current)
        var c = a.feed(st.feed("ls"))
        assertEquals(shown + "ls", c.current)
        c = a.feed(st.feed("\b\b" + long))
        assertTrue(c.completed.isEmpty()); assertEquals(shown + long, c.current)
        c = a.feed(st.feed("\u001b[A\r" + p + "ls\u001b[K\r\n\r\u001b[K\u001b[A" + "\u001b[C".repeat(23)))
        assertTrue(c.completed.isEmpty()); assertEquals(shown + "ls", c.current)
        c = a.feed(st.feed("\b\b" + long))
        assertTrue(c.completed.isEmpty()); assertEquals(shown + long, c.current)
        c = a.feed(st.feed("\r\n\u001b[?2004l\rok\r\n"))
        assertEquals(listOf(shown + long, "ok"), c.completed)
        assertEquals("", c.current)
    }

    @Test fun cursorMovesDeleteAndInsert() {
        val st = AnsiStripper(markers = true)
        val a = SessionLineAssembler()
        assertEquals("abXdef", a.feed(st.feed("abcdef\r\u001b[2CX")).current)
        assertEquals("abXef", a.feed(st.feed("\u001b[P")).current)
        assertEquals("abX ef", a.feed(st.feed("\u001b[@")).current)
        assertEquals("", a.feed(st.feed("\u001b[2K")).current.trim())
        assertEquals("    Z", SessionLineAssembler().feed(st.feed("\u001b[5GZ")).current)
    }

    @Test fun bashBackspaceErasesWithMarkers() {
        val st = AnsiStripper(markers = true)
        val a = SessionLineAssembler()
        a.feed(st.feed("# lss"))
        assertEquals("# ls", a.feed(st.feed("\b\u001b[K")).current)
        val clr = a.feed(st.feed("\r\nold\r\n\u001b[H\u001b[2J# "))
        assertTrue(clr.cleared)
        assertTrue(clr.completed.isEmpty())
        assertEquals("# ", clr.current)
        assertEquals("# ", a.flush())
        assertNull(a.flush())
    }

    @Test fun longLineIsCommitted() {
        val a = SessionLineAssembler(maxLineChars = 4)
        val c = a.feed("abcdef")
        assertEquals(listOf("abcd"), c.completed)
        assertEquals("ef", c.current)
    }

 // ------------------------------------------------------------ controlador / fin de sesión

    private class Sink : LinuxSessionController.Sink {
        val chunks = mutableListOf<LineChunk>()
        var ended = 0
        var last: String? = null
        override fun onOutput(chunk: LineChunk) { chunks += chunk }
        override fun onEnded(lastLine: String?) { ended++; last = lastLine }
    }

    @Test fun controllerForwardsOutputResizeAndEnd() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val session = FakeShellSession()
            val size = MutableStateFlow(80 to 24)
            val sink = Sink()
            val c = LinuxSessionController(session, scope, size, sink)
            c.start()
            assertEquals(listOf(80 to 24), session.sizes)
            size.value = 100 to 30
            size.value = 100 to 30
            assertEquals(listOf(80 to 24, 100 to 30), session.sizes)

            session.emit("\u001b[32mhel")
            session.emit("lo\u001b[0m\r\n$ ")
            assertEquals(listOf("hello"), sink.chunks.flatMap { it.completed })
            assertEquals("$ ", sink.chunks.last().current)

            c.send("ls\n")
            assertEquals(listOf("ls\n"), session.written)

            session.end()
            assertEquals(1, sink.ended)
            assertEquals("$ ", sink.last)
            assertTrue(session.closed)
            assertTrue(c.ended)
            c.send("ignored")
            c.finish()
            assertEquals(1, sink.ended)
            assertEquals(listOf("ls\n"), session.written)
        } finally {
            scope.cancel()
        }
    }

    @Test fun controllerWaitsForLateStart() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val session = FakeShellSession(running = false)
            val sink = Sink()
            val c = LinuxSessionController(session, scope, MutableStateFlow(40 to 20), sink)
            c.start()
            assertFalse(c.ended)
            session.start()
            assertFalse(c.ended)
            session.end()
            assertTrue(c.ended)
            assertEquals(1, sink.ended)
        } finally {
            scope.cancel()
        }
    }
}
