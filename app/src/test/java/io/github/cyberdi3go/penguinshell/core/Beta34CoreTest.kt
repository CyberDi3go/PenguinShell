/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.ui.linux.SessionSentinel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** el fade del clear no borra salida nueva; el autocompletado anima también en sesión Linux. */
class R34CoreTest {
    private fun src(rel: String) = File("src/main/java/io/github/cyberdi3go/penguinshell/$rel").readText()

    private fun funBody(src: String, name: String): String {
        val sig = Regex("""fun $name\s*\(""")
        val m = sig.find(src) ?: error("no $name")
        val start = src.indexOf('{', m.range.last)
        var depth = 0
        for (i in start until src.length) {
            when (src[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return src.substring(start, i + 1)
                }
            }
        }
        error("unclosed $name")
    }

    @Test fun appendTextYPaintLinuxAdelantanElFadeAntesDeMutar() {
        val vm = src("ui/TerminalViewModel.kt")
        val appendText = funBody(vm, "appendText")
        val paint = funBody(vm, "paintLinuxOutput")
        val append = funBody(vm, "append")
        for (body in listOf(appendText, paint, append)) {
            assertTrue(body.contains("mutateLines") || body.contains("flushPendingClear"))
        }
        val beforeCleared = paint.substringBefore("if (chunk.cleared)")
        assertTrue("fade no se adelanta antes del clear de bash", beforeCleared.contains("mutateLines") || beforeCleared.contains("flushPendingClear"))
        val beforeAddAll = appendText.substringBefore("lines.addAll")
        assertTrue("appendText no adelanta antes de addAll", beforeAddAll.contains("mutateLines") || beforeAddAll.contains("flushPendingClear"))
        val paintBeforeAddAll = paint.substringBefore("lines.addAll")
        assertTrue("paintLinux no adelanta antes de addAll", paintBeforeAddAll.contains("mutateLines") || paintBeforeAddAll.contains("flushPendingClear"))
 // El propio clear del fader no pasa por mutateLines (evitar un flush recursivo).
        assertTrue(vm.contains("doClear = { lines.clear()"))
        assertFalse(funBody(vm, "flushPendingClear").contains("mutateLines"))
    }

    @Test fun avisoDuranteElFadeNoSePierde() {
        val lines = mutableListOf("old")
        val f = ClearFader({ lines.clear() }, {})
        assertTrue(f.request(animate = true))
        f.ahead { lines.add("permission denied") } // appendText / aviso
        assertEquals(listOf("permission denied"), lines)
        f.complete()
        assertEquals(listOf("permission denied"), lines)
        assertFalse(f.pending)
    }

    @Test fun salidaLinuxDuranteElFadeNoSePierde() {
        val lines = mutableListOf("old")
        val f = ClearFader({ lines.clear() }, {})
        assertTrue(f.request(animate = true))
        f.ahead { lines.addAll(listOf("PING 1", "PING 2")) } // paintLinuxOutput / ping o tail
        assertEquals(listOf("PING 1", "PING 2"), lines)
        f.complete()
        assertEquals(listOf("PING 1", "PING 2"), lines)
    }

    @Test fun clearDeBashDuranteElFadeNoBorraLoNuevo() {
        val lines = mutableListOf("old-1", "old-2")
        val f = ClearFader({ lines.clear() }, {})
        assertTrue(f.request(animate = true))
 // chunk.cleared + completed: adelantar, vaciar (bash) y pintar lo nuevo.
        f.ahead {
            lines.clear()
            lines.add("after bash clear")
        }
        assertEquals(listOf("after bash clear"), lines)
        f.complete()
        assertEquals(listOf("after bash clear"), lines)
        assertFalse(f.pending)
    }

    @Test fun autocompletarEnSesionLinuxAnimaElTramoVisibleTrasElCentinela() {
        val before = "gi"
        val after = "git "
        val from = AcceptFx.fromIndex(before, after)
        assertEquals(2, from)
 // Ya no se apaga por estar en sesión Linux.
        assertTrue(AcceptFx.applies(from, after.length, password = false))
        assertFalse(AcceptFx.applies(from, after.length, password = true))
        val field = SessionSentinel.CHAR + after
        val visible = field.removePrefix(SessionSentinel.CHAR.toString())
        assertEquals(after, visible)
        assertEquals("t ", visible.substring(from, after.length))
        assertFalse(visible.substring(from, after.length).contains(SessionSentinel.CHAR))
        val il = src("ui/terminal/InputLine.kt")
        assertFalse(
            Regex("""AcceptFx\.applies\([^)]*state\.linux""").containsMatchIn(il),
        )
        assertTrue(il.contains("SentinelTransformation") && il.contains("acceptVeil"))
    }
}
