/*
 * Terminal Launcher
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** línea de contraseña en la sesión Linux (eco apagado). */
class PasswordModeTest {

    private class Sink : LinuxSessionController.Sink {
        override fun onOutput(chunk: LineChunk) = Unit
        override fun onEnded(lastLine: String?) = Unit
    }

    private class EchoSession(var echo: Boolean?) {
        val fake = object : io.github.cyberdi3go.penguinshell.api.ShellSession by FakeShellSession() {
            override fun echoEnabled(): Boolean? = echo
        }
    }

    private fun run(session: io.github.cyberdi3go.penguinshell.api.ShellSession, block: (LinuxSessionController) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val c = LinuxSessionController(session, scope, MutableStateFlow(80 to 24), Sink())
            c.start()
            block(c)
        } finally {
            scope.cancel()
        }
    }

    @Test fun heuristicMatchesPrompts() {
        listOf(
            "[sudo] password for user: ", "Password:", "New password: ", "Retype new password:",
            "Contraseña: ", "PASSWORD:", "[sudo] contraseña para user: ",
        ).forEach { assertTrue(it, LinuxSessionController.isPasswordPrompt(it)) }
        listOf("user@host:~$ ", "", "password reset done", "echo password: hi").forEach {
            assertFalse(it, LinuxSessionController.isPasswordPrompt(it))
        }
    }

    @Test fun defaultEchoIsNull() {
        assertNull(FakeShellSession().echoEnabled())
    }

    @Test fun heuristicModeHidesUntilEnterAndSkipsHistory() {
        val s = FakeShellSession()
        run(s) { c ->
            c.enter("ls")
            s.emit("[sudo] password for user: ")
            assertTrue(c.passwordMode)
            assertNull(c.predict("l"))
            assertEquals("sec", c.acceptOrTab("sec", "ret")) // Tab no hace nada
            c.enter("secret")
            assertFalse(c.passwordMode)
 // con el eco desconocido (null) no se guarda NADA (fail-closed), ni "ls".
            assertEquals(emptyList<String>(), c.history.entries)
            assertEquals(listOf("ls\n", "secret\n"), s.written)
            assertNull(c.predict("l"))
        }
    }

    @Test fun ctrlCEndsPasswordMode() {
        val s = FakeShellSession()
        run(s) { c ->
            s.emit("Password: ")
            assertTrue(c.passwordMode)
            c.interrupt()
            assertFalse(c.passwordMode)
        }
    }

    @Test fun echoStateWinsOverHeuristic() {
        val e = EchoSession(echo = false)
        run(e.fake) { c ->
            assertTrue(c.passwordMode) // eco apagado sin prompt reconocible
            c.enter("hunter2")
            assertTrue(c.history.entries.isEmpty())
            e.echo = true
            assertFalse(c.passwordMode)
        }
        val on = EchoSession(echo = true)
        run(on.fake) { c ->
            assertFalse(c.passwordMode)
        }
    }
}
