/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.api.LinuxPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * con bash libre o arrancando la edición es local. Antes, flechas, Tab, retroceso, Ctrl+W,
 * Ctrl+R y Ctrl+letra llegaban a readline y le dejaban texto que la app no veía: flecha arriba + Intro y luego
 * `grok` ejecutaba `lsgrok`, el eco no se filtraba y quedaban restos y prompts de más.
 */
class R7LocalLineTest {
    @Test fun ownsOnlyWhenBashIsIdleOrStarting() {
        for (ph in LinuxPhase.values()) {
            val expected = ph == LinuxPhase.FREE || ph == LinuxPhase.STARTING
            assertEquals("fase $ph", expected, LocalLine.owns(sessionOpen = true, phase = ph, fullScreen = false, password = false))
        }
        assertFalse("sin sesión", LocalLine.owns(false, LinuxPhase.FREE, false, false))
        assertFalse("pantalla completa", LocalLine.owns(true, LinuxPhase.FREE, true, false))
        assertFalse("contraseña", LocalLine.owns(true, LinuxPhase.FREE, false, true))
    }

    @Test fun ctrlKeysStayLocalExceptCtrlDOnEmptyLine() {
        for (c in "abcefghijklmnopqrstuvwxyzABCRUW") assertFalse("Ctrl+$c", LocalLine.ctrlGoesToPty(c, owns = true, inputEmpty = true))
        assertTrue(LocalLine.ctrlGoesToPty('d', owns = true, inputEmpty = true))
        assertTrue(LocalLine.ctrlGoesToPty('D', owns = true, inputEmpty = true))
        assertFalse("Ctrl+D con texto", LocalLine.ctrlGoesToPty('d', owns = true, inputEmpty = false))
        for (c in "rwud") assertTrue("orden en marcha: Ctrl+$c al pty", LocalLine.ctrlGoesToPty(c, owns = false, inputEmpty = false))
    }

    private fun vm(): String {
        val rel = "java/io/github/cyberdi3go/penguinshell/ui/TerminalViewModel.kt"
        return listOf(File("src/main/$rel"), File("app/src/main/$rel")).first { it.exists() }.readText()
    }

    private fun body(src: String, fn: String): String {
        val i = src.indexOf("fun $fn(")
        assertTrue("falta $fn", i >= 0)
        val open = src.indexOf('{', i)
        var depth = 0
        for (j in open until src.length) {
            if (src[j] == '{') depth++
            if (src[j] == '}') { depth--; if (depth == 0) return src.substring(i, j + 1) }
        }
        error("sin cierre $fn")
    }

    @Test fun everyKeyPathToReadlineChecksLocalLine() {
        val src = vm()
        for (fn in listOf("moveCursor", "ctrlKey", "onExtraKey", "interrupt", "historyPrev", "historyNext", "repeatLast",
            "applyTab", "startSearch", "acceptSuggestion", "sessionBackspace", "deleteWord")) {
            val b = body(src, fn)
            assertTrue("$fn debe comprobar la línea local antes de escribir en el pty", "localLine()" in b)
        }
        assertTrue("Ctrl+C con órdenes en cola sigue vaciando la cola", "linuxShellState().queued > 0" in body(src, "interrupt"))
    }
}
