/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import android.view.KeyEvent
import io.github.cyberdi3go.penguinshell.ui.fake.FakeShellSession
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

/** entrada cruda en pantalla completa (nano no recibía nada) y fin del parpadeo. */
class R23RawInputFlickerTest {
    private val e = "\u001B"

 // ------------------------------------------------------------ entrada cruda

    @Test fun enterIsCarriageReturnAndBackspaceIsDel() {
        assertEquals("\r", RawKeys.key(KeyEvent.KEYCODE_ENTER, '\n'.code))
        assertEquals("\r", RawKeys.key(KeyEvent.KEYCODE_NUMPAD_ENTER, 0))
        assertEquals("\u007F", RawKeys.key(KeyEvent.KEYCODE_DEL, 0))
        assertEquals("\t", RawKeys.key(KeyEvent.KEYCODE_TAB, 0))
        assertEquals("$e[Z", RawKeys.key(KeyEvent.KEYCODE_TAB, 0, shift = true))
        assertEquals(e, RawKeys.key(KeyEvent.KEYCODE_ESCAPE, 0))
    }

    @Test fun ctrlLettersReachThePtyAsControlBytes() {
        assertEquals("\u000F", RawKeys.key(KeyEvent.KEYCODE_O, 'o'.code, ctrl = true)) // ^O guardar
        assertEquals("\u0018", RawKeys.key(KeyEvent.KEYCODE_X, 'x'.code, ctrl = true)) // ^X salir
        assertEquals("\u0003", RawKeys.key(KeyEvent.KEYCODE_C, 'c'.code, ctrl = true)) // ^C
        assertEquals("\u000B", RawKeys.key(KeyEvent.KEYCODE_K, 'k'.code, ctrl = true))
    }

    @Test fun printableKeysAndAltPrefix() {
        assertEquals("a", RawKeys.key(KeyEvent.KEYCODE_A, 'a'.code))
        assertEquals("A", RawKeys.key(KeyEvent.KEYCODE_A, 'A'.code, shift = true))
        assertEquals("ñ", RawKeys.key(KeyEvent.KEYCODE_N, 'ñ'.code))
        assertEquals("${e}u", RawKeys.key(KeyEvent.KEYCODE_U, 'u'.code, alt = true))
        assertNull(RawKeys.key(KeyEvent.KEYCODE_SHIFT_LEFT, 0))
    }

    @Test fun arrowsFollowApplicationCursorMode() {
        assertEquals("$e[A", RawKeys.key(KeyEvent.KEYCODE_DPAD_UP, 0, appCursor = false))
        assertEquals("${e}OA", RawKeys.key(KeyEvent.KEYCODE_DPAD_UP, 0, appCursor = true))
        assertEquals("${e}OB", RawKeys.key(KeyEvent.KEYCODE_DPAD_DOWN, 0, appCursor = true))
        assertEquals("${e}OC", RawKeys.key(KeyEvent.KEYCODE_DPAD_RIGHT, 0, appCursor = true))
        assertEquals("${e}OD", RawKeys.key(KeyEvent.KEYCODE_DPAD_LEFT, 0, appCursor = true))
        assertEquals("$e[5~", RawKeys.key(KeyEvent.KEYCODE_PAGE_UP, 0))
        assertEquals("$e[3~", RawKeys.key(KeyEvent.KEYCODE_FORWARD_DEL, 0))
    }

    @Test fun imeCommitAndCompositionAreDiffedIntoKeystrokes() {
 // commitText directo
        assertEquals("hola", RawKeys.composeDiff("", "hola"))
 // el IME compone «h», «ho», «hol»: cada paso solo añade la letra nueva
        assertEquals("h", RawKeys.composeDiff("", "h"))
        assertEquals("o", RawKeys.composeDiff("h", "ho"))
 // autocorrección: «hoal» → «hola» borra 2 y reescribe 2
        assertEquals("\u007F\u007Fla", RawKeys.composeDiff("hoal", "hola"))
 // el Intro del IME es \r
        assertEquals("\r", RawKeys.text("\n"))
        assertEquals("a\rb", RawKeys.text("a\r\nb"))
    }

    @Test fun armedCtrlTurnsALetterIntoItsControlByte() {
        assertEquals("\u0018", RawKeys.resolve("x", ctrlArmed = true))
        assertEquals("\u000F", RawKeys.resolve("o", ctrlArmed = true))
        assertEquals("\u0003", RawKeys.resolve("c", ctrlArmed = true))
        assertEquals("x", RawKeys.resolve("x", ctrlArmed = false))
        assertEquals("\u007F", RawKeys.resolve("\u007F", ctrlArmed = true))
        assertEquals("$e[A", RawKeys.resolve("$e[A", ctrlArmed = true))
    }

 // ------------------------------------------------------------ parpadeo

 /** Cada trozo de una pantalla repartida: la publicación espera al silencio y pinta UN fotograma. */
    private fun publishes(chunkTimes: List<Long>): List<Long> {
        val out = mutableListOf<Long>()
        var first = -1L; var last = -1L
        var t = 0L
        val sorted = chunkTimes.sorted()
        var i = 0
        val end = (sorted.maxOrNull() ?: 0L) + 200
        while (t <= end) {
            while (i < sorted.size && sorted[i] <= t) { if (first < 0) first = sorted[i]; last = sorted[i]; i++ }
            if (first >= 0 && ScreenBurst.delayFor(t, first, last) == 0L && (i >= sorted.size || sorted[i] > t)) {
                out += t; first = -1; last = -1
            }
            t++
        }
        return out
    }

    @Test fun aRedrawSplitInManyReadsPublishesOneCompleteFrame() {
 // nano redibuja en 6 lecturas del pty separadas 2 ms: antes se pintaba tras la primera (a medias)
        val times = listOf(0L, 2, 4, 6, 8, 10)
        val p = publishes(times)
        assertEquals(1, p.size)
        assertEquals(10L + ScreenBurst.QUIET_MS, p[0])
    }

    @Test fun continuousOutputStillPublishesAtMostEveryMaxWait() {
        val times = (0L..300L step 4).toList()
        val p = publishes(times)
        assertTrue("publicaciones=${p.size}", p.size in 5..8)
        assertTrue(p.zipWithNext().all { (a, b) -> b - a <= ScreenBurst.MAX_WAIT_MS + 4 })
    }

    @Test fun onlyEnteringOrLeavingPaintsImmediately() {
        assertTrue(ScreenBurst.flushImmediately(true))
        assertFalse(ScreenBurst.flushImmediately(false))
    }

    private class Sink : LinuxSessionController.Sink {
        val modes = mutableListOf<Boolean>() // true = rejilla, false = vista normal
        var screen: VtScreen? = null
        override fun onOutput(chunk: LineChunk) = Unit
        override fun onEnded(lastLine: String?) = Unit
        override fun onScreen(screen: VtScreen?) { this.screen = screen; modes += (screen != null) }
    }

    private val nanoStart = "$e[?1049h$e[22;0;0t$e[1;24r$e(B$e[m$e[?1h$e=$e[H$e[2J$e[1;1H$e[7m  GNU nano 7.2$e[K$e[m" +
        "$e[22;1H$e[7m^O$e[m Write Out$e[23;1H$e[7m^X$e[m Exit$e[2;1H$e[?25h"

    @Test fun nanoSessionKeepsOneGridAndSendsOneResize() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val session = FakeShellSession()
            val sink = Sink()
            val c = LinuxSessionController(session, scope, MutableStateFlow(80 to 24), sink, providerEcho = { true })
            c.start()
            c.enter("nano")
            session.emit(nanoStart)
            val startSizes = session.sizes.size
 // la vista mide varias veces el MISMO tamaño (recomposiciones): un solo TIOCSWINSZ
            repeat(10) { c.resizeScreen(60, 20) }
 // 30 redibujados completos (borrar + filas) como hace nano al teclear
            repeat(30) { n ->
                session.emit("$e[H$e[2J$e[1;1H  GNU nano 7.2 $n$e[K$e[22;1H^O Write Out$e[2;1Hx".repeat(1))
            }
 // el tamaño no cambia: tampoco se manda otro
            assertEquals(listOf(60 to 20), session.sizes.drop(startSizes))
 // un único cambio de vista: entrar (nunca sale ni vuelve a entrar durante la sesión)
            assertEquals(listOf(true), sink.modes.distinct())
            assertEquals(1, sink.modes.zipWithNext().count { it.first != it.second } + 1)
            assertTrue(sink.screen!!.rowText(0).contains("GNU nano 7.2 29"))
            assertTrue(sink.screen!!.appCursorKeys) // nano activa ESC[?1h: flechas en modo aplicación
        } finally {
            scope.cancel()
        }
    }

    @Test fun bytesTypedInNanoReachThePtyRaw() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val session = FakeShellSession()
            val sink = Sink()
            val c = LinuxSessionController(session, scope, MutableStateFlow(80 to 24), sink, providerEcho = { true })
            c.start()
            c.enter("nano")
            session.emit(nanoStart)
            assertTrue(sink.screen != null)
            val before = session.written.size
            listOf("h", "\r", "\u007F", "\u000F", "$e[A", "\u0018").forEach { c.send(it) }
            assertEquals(listOf("h", "\r", "\u007F", "\u000F", "$e[A", "\u0018"), session.written.drop(before))
        } finally {
            scope.cancel()
        }
    }
}
