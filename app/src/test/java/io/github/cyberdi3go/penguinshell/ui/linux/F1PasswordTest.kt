/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.api.ShellSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.CharBuffer

/** prompts de contraseña, modo oculto, campo secreto y asistente. */
class F1PasswordTest {

 // ------------------------------------------------------------ detector de prompts

    @Test fun detectsPasswordPrompts() {
        listOf(
            "[sudo] password for user: ",
            "Password:",
            "password: ",
            "New password: ",
            "Retype new password: ",
            "Contraseña: ",
            "CONTRASEÑA:",
            "[sudo] contraseña para user: ",
        ).forEach { assertTrue(it, LinuxSessionController.isPasswordPrompt(it)) }
    }

    @Test fun ignoresNonPrompts() {
        listOf(
            "user@localhost:~$ ",
            "echo password",
            "Password: wrong, try again later",
            "",
            "x".repeat(300) + "password:",
        ).forEach { assertFalse(it, LinuxSessionController.isPasswordPrompt(it)) }
    }

 // ------------------------------------------------------------ modo oculto: nada al historial ni predicción

    private class Session(var echo: Boolean?) : ShellSession {
        val out = MutableSharedFlow<String>(extraBufferCapacity = 16)
        val written = mutableListOf<String>()
        override val output: Flow<String> = out
        override fun write(text: String) { written += text }
 /** Solo en el test: copia descodificada para comprobar; la app nunca crea un String. */
        val bytesWritten = mutableListOf<String>()
        override fun writeBytes(bytes: ByteArray) { bytesWritten += String(bytes, Charsets.UTF_8) }
        override fun resize(cols: Int, rows: Int) = Unit
        override val isRunning: StateFlow<Boolean> = MutableStateFlow(true)
        override fun close() = Unit
        override fun echoEnabled(): Boolean? = echo
    }

    private object NoSink : LinuxSessionController.Sink {
        override fun onOutput(chunk: LineChunk) = Unit
        override fun onEnded(lastLine: String?) = Unit
    }

    private fun run(s: Session, block: (LinuxSessionController) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val c = LinuxSessionController(s, scope, MutableStateFlow(80 to 24), NoSink)
            c.start()
            block(c)
        } finally {
            scope.cancel()
        }
    }

    @Test fun providerEchoWinsOverSessionAndHeuristic() {
        val s = Session(echo = true)
        var provider: Boolean? = false
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val c = LinuxSessionController(s, scope, MutableStateFlow(80 to 24), NoSink, providerEcho = { provider })
            c.start()
            assertTrue(c.passwordMode) // proveedor: eco apagado, aunque la sesión diga lo contrario
            provider = true
            s.out.tryEmit("[sudo] password for user: ")
            assertTrue(!c.passwordMode) // proveedor: eco encendido gana a la heurística
            provider = null
            assertTrue(!c.passwordMode) // sesión: eco encendido
            s.echo = null
            assertTrue(c.passwordMode) // ambos null: heurística
        } finally {
            scope.cancel()
        }
    }

    @Test fun hiddenModeHasNoPredictionAndNoHistory() {
        val s = Session(echo = true)
        run(s) { c ->
            c.enter("apt update")
            assertEquals(" update", c.predict("apt"))
            s.echo = false
            assertTrue(c.passwordMode)
            assertNull(c.predict("apt"))
            c.enter("apt secret")
            val chars = "hunter2".toCharArray()
            assertTrue(c.sendSecret(chars))
            s.echo = true
            assertEquals(listOf("apt update"), c.history.entries)
            assertEquals(" update", c.predict("apt"))
        }
    }

    @Test fun heuristicHiddenModeWhenEchoUnknown() {
        val s = Session(echo = null)
        run(s) { c ->
            s.out.tryEmit("[sudo] password for user: ")
            assertTrue(c.passwordMode)
            assertNull(c.predict("a"))
            assertTrue(c.sendSecret("pw".toCharArray()))
            assertFalse(c.passwordMode) // se acaba al mandar
            assertTrue(c.history.entries.isEmpty())
        }
    }

 // ------------------------------------------------------------ campo secreto: se borra al enviar

    private class FakeEditable(text: String) : SecretSource {
        val buf = StringBuilder(text)
        var cleared = 0
        override val length: Int get() = buf.length
        override fun getChars(start: Int, end: Int, dest: CharArray, destOff: Int) = buf.getChars(start, end, dest, destOff)
        override fun clear() { buf.setLength(0); cleared++ }
    }

    @Test fun secretIsClearedAndWipedAfterSubmit() {
        val src = FakeEditable("s3cr3t")
        var seen: CharArray? = null
        var copy = ""
        assertTrue(SecretInput.submit(src) { chars -> seen = chars; copy = String(chars); true })
        assertEquals("s3cr3t", copy)
        assertEquals(0, src.length)
        assertEquals(1, src.cleared)
        assertTrue(seen!!.all { it == '\u0000' })
    }

    @Test fun secretIsClearedEvenIfSinkFails() {
        val src = FakeEditable("pw")
        var seen: CharArray? = null
        assertFalse(SecretInput.submit(src) { chars -> seen = chars; throw IllegalStateException() })
        assertEquals(0, src.length)
        assertTrue(seen!!.all { it == '\u0000' })
    }

    @Test fun utf8WithoutString() {
        val b = SecretInput.utf8("añ€".toCharArray(), newline = true)
        assertArrayEquals(byteArrayOf(0x61, 0xC3.toByte(), 0xB1.toByte(), 0xE2.toByte(), 0x82.toByte(), 0xAC.toByte(), 0x0A), b)
        SecretInput.wipe(b)
        assertTrue(b.all { it == 0.toByte() })
    }

    @Test fun hiddenModeSendsBytesAndNewline() {
        val s = Session(echo = false)
        run(s) { c ->
            val src = FakeEditable("pw")
            SecretInput.submit(src) { c.sendSecret(it) }
            assertEquals(listOf("pw\n"), s.bytesWritten)
            assertTrue("la contraseña no pasa por write(String)", s.written.isEmpty())
            assertEquals(0, src.length)
        }
    }

 // ------------------------------------------------------------ asistente

    private fun v(a: String, b: String) = PasswordSetupRules.validate(CharBuffer.wrap(a.toCharArray()), CharBuffer.wrap(b.toCharArray()))

    @Test fun wizardValidation() {
        assertEquals(PasswordSetupRules.Result.OK, v("abc", "abc"))
        assertEquals(PasswordSetupRules.Result.EMPTY, v("", ""))
        assertEquals(PasswordSetupRules.Result.EMPTY, v("   ", "   "))
        assertEquals(PasswordSetupRules.Result.EMPTY, v("a\nb", "a\nb"))
        assertEquals(PasswordSetupRules.Result.MISMATCH, v("abc", "abd"))
        assertEquals(PasswordSetupRules.Result.MISMATCH, v("abc", "abcd"))
        assertEquals(PasswordSetupRules.Result.MISMATCH, v("abc", ""))
        assertEquals(PasswordSetupRules.Result.TOO_LONG, v("x".repeat(257), "x".repeat(257)))
        assertNull(PasswordSetupRules.message(PasswordSetupRules.Result.OK))
        assertFalse(PasswordSetupRules.message(PasswordSetupRules.Result.MISMATCH)!!.contains("abc"))
    }

    @Test fun userNameSanitized() {
        assertEquals("ana", LinuxUserName.sanitize("Ana"))
        assertEquals("j_doe-2", LinuxUserName.sanitize(" J_Doe-2 "))
        assertEquals("user", LinuxUserName.sanitize(""))
        assertEquals("user", LinuxUserName.sanitize(null))
        assertEquals("user", LinuxUserName.sanitize("1abc"))
        assertEquals("user", LinuxUserName.sanitize("root"))
        assertEquals("user", LinuxUserName.sanitize("ñ€"))
        assertEquals("ab", LinuxUserName.sanitize("a b"))
        assertEquals(32, LinuxUserName.sanitize("a".repeat(40)).length)
    }
}
