/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.api.ShellSession
import io.github.cyberdi3go.penguinshell.core.CrashLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/** nada de lo que pase al procesar la salida cierra la sesión (ni manda SIGHUP a nano). */
class R26TuiTest {
    private class Pty : ShellSession {
        val out = MutableSharedFlow<String>(extraBufferCapacity = 64)
        override val output = out
        val running = MutableStateFlow(true)
        override val isRunning: StateFlow<Boolean> = running
        var closed = 0
        val written = StringBuilder()
        override fun write(text: String) { written.append(text) }
        override fun close() { closed++; running.value = false }
        override fun resize(cols: Int, rows: Int) {}
    }

    @Test fun unFalloAlPintarNoCierraLaSesionYQuedaEnCrashlog() {
        val dir = Files.createTempDirectory("b26").toFile()
        CrashLog.install(dir, "1.0.0-beta")
        CrashLog.clear()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val pty = Pty()
            var fail = true
            var last: VtScreen? = null
            var ended = false
            val sink = object : LinuxSessionController.Sink {
                override fun onOutput(chunk: LineChunk) = Unit
                override fun onEnded(lastLine: String?) { ended = true }
                override fun onScreen(screen: VtScreen?) {
                    if (screen != null && fail) { fail = false; throw IllegalStateException("boom") }
                    last = screen
                }
            }
            val c = LinuxSessionController(pty, scope, MutableStateFlow(40 to 20), sink)
            c.start()
            pty.out.tryEmit("\u001B[?1049h\u001B[H\u001B[7m  GNU nano 8.4  New Buffer\u001B[m")
            pty.out.tryEmit("\u001B[19;1H^G Help  ^X Exit")
            assertEquals(0, pty.closed)
            assertFalse(ended)
            assertFalse(c.ended)
 // La sesión sigue: llega más salida y se pinta; la entrada sigue yendo al pty (Ctrl+X = 0x18).
            assertNotNull(last)
            assertTrue(last!!.mapRows { last!!.rowText(it) }.any { it.contains("^X Exit") })
            c.send("\u0018")
            assertEquals("\u0018", pty.written.toString())
            val log = CrashLog.last()!!
            assertTrue(log.contains("pty-output (recovered)"))
            assertTrue(log.contains("java.lang.IllegalStateException"))
        } finally {
            scope.cancel()
            CrashLog.clear()
            dir.deleteRecursively()
        }
    }

    @Test fun ctrlDeLaBarraMasLetraVaAlPty() {
        assertEquals("\u0018", RawKeys.resolve("x", ctrlArmed = true))
        assertEquals("\u0018", RawKeys.resolve("X", ctrlArmed = true))
        assertEquals("x", RawKeys.resolve("x", ctrlArmed = false))
    }
}
