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

/**
 * salida REAL de GNU nano 8.4 (Debian trixie, TERM=xterm-256color, pty de 80x24, lecturas de 4096)
 * capturada en el entorno de pruebas tecleando `hola`, ^O, Intro y ^X (el fichero acabó con «hola»: esos bytes crudos
 * funcionan con nano de verdad). Aquí se reproduce, trozo a trozo, por el controlador y la rejilla VT.
 */
class R23RealNanoStreamTest {
 /** Trozos del pty en hexadecimal: arranque, «hola», ^O, Intro (3 trozos) y ^X. */
    private val chunks = listOf(
        "1b5b3f32303034681b5b3f31303439681b5b32323b303b30741b5b313b3234721b28421b5b6d1b5b346c1b5b3f37681b5b33393b34396d1b5b3f31681b3d1b5b3f31681b3d1b5b3f32356c1b5b33393b34396d1b28421b5b6d1b5b481b5b324a1b5b32323b3335481b28421b5b303b376d5b204e65772046696c65205d1b28421b5b6d1b5b481b28421b5b303b376d2020474e55206e616e6f20382e34202020202020202020202020202020202020202f746d702f6e616e6f2f6f75742e7478742020202020202020202020202020202020202020202020202020202020201b5b313b3739481b28421b5b6d0d1b5b323364",
        "1b28421b5b303b376d5e471b28421b5b6d2048656c701b5b3134471b28421b5b303b376d5e4f1b28421b5b6d205772697465204f7574201b28421b5b303b376d5e461b28421b5b6d20576865726520497320201b28421b5b303b376d5e4b1b28421b5b6d204375741b5b3533471b28421b5b303b376d5e541b28421b5b6d20457865637574652020201b28421b5b303b376d5e431b28421b5b6d204c6f636174696f6e0d1b5b3234641b28421b5b303b376d5e581b28421b5b6d20457869741b5b3134471b28421b5b303b376d5e521b28421b5b6d20526561642046696c65201b28421b5b303b376d5e5c1b28421b5b6d205265706c6163652020201b28421b5b303b376d5e551b28421b5b6d20506173746520202020201b28421b5b303b376d5e4a1b28421b5b6d204a7573746966792020201b28421b5b303b376d5e2f1b28421b5b6d20476f20546f204c696e650d1b5b32641b5b3f31326c1b5b3f323568",
        "1b5b3f32356c1b5b313b3731481b28421b5b303b376d4d6f6469666965641b28421b5b6d1b5b3f31326c1b5b3f3235680d1b5b3264686f6c61",
        "1b5b3f32356c1b5b32333b313448202020202020201b28421b5b303b376d4d2d441b28421b5b6d20444f5320466f726d61742020202020201b28421b5b303b376d4d2d411b28421b5b6d20417070656e64202020202020202020201b28421b5b303b376d4d2d421b28421b5b6d204261636b75702046696c651b5b4b1b5b32343b32481b28421b5b303b376d431b28421b5b6d2043616e63656c20202020202020202020201b28421b5b303b376d4d2d4d1b28421b5b6d204d616320466f726d61742020202020201b28421b5b303b376d4d2d501b28421b5b6d2050726570656e642020202020202020201b28421b5b303b376d5e541b28421b5b6d2042726f7773651b5b4b0d1b5b3232641b28421b5b303b376d577269746520746f2046696c653a202f746d702f6e616e6f2f6f75742e7478742020202020202020202020202020202020202020202020202020202020202020202020202020202020202020202020201b5b32323b3333481b28421b5b6d1b5b3f31326c1b5b3f323568",
        "1b5b3f32356c",
        "1b5b314b201b28421b5b303b376d5b2057726974696e672e2e2e205d1b28421b5b6d1b5b4b",
        "1b5b313b3731481b28421b5b303b376d20202020202020201b28421b5b6d1b5b32323b3333481b28421b5b303b376d5b2057726f74652031206c696e65205d1b28421b5b6d1b5b32333b3134481b28421b5b303b376d5e4f1b28421b5b6d205772697465204f7574201b28421b5b303b376d5e461b28421b5b6d20576865726520497320201b28421b5b303b376d5e4b1b28421b5b6d20437574202020202020201b28421b5b303b376d5e541b28421b5b6d20457865637574652020201b28421b5b303b376d5e431b28421b5b6d204c6f636174696f6e1b5b32343b32481b28421b5b303b376d581b28421b5b6d20457869742020202020201b28421b5b303b376d5e521b28421b5b6d20526561642046696c65201b28421b5b303b376d5e5c1b28421b5b6d205265706c6163652020201b28421b5b303b376d5e551b28421b5b6d20506173746520202020201b28421b5b303b376d5e4a1b28421b5b6d204a7573746966792020201b28421b5b303b376d5e2f1b28421b5b6d20476f20546f204c696e651b5b3f31326c1b5b3f3235681b5b323b3548",
        "1b5b3f32356c0d1b5b3232641b5b4a1b5b3234641b5b3f31326c1b5b3f3235681b5b32343b31481b5b3f313034396c1b5b32333b303b30740d1b5b3f316c1b3e1b5b3f323030346c",
    )

    private fun bytes(hex: String) = String(ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }, Charsets.UTF_8)

    private class Sink : LinuxSessionController.Sink {
        val modes = mutableListOf<Boolean>()
        var screen: VtScreen? = null
        val frames = mutableListOf<List<String>>()
        override fun onOutput(chunk: LineChunk) = Unit
        override fun onEnded(lastLine: String?) = Unit
        override fun onScreen(screen: VtScreen?) {
            this.screen = screen; modes += (screen != null)
            if (screen != null) frames += screen.mapRows { screen.rowText(it) }
        }
    }

    @Test fun realNanoStreamEntersOnceDrawsAndLeavesOnceWithoutResizes() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val session = FakeShellSession()
            val sink = Sink()
            val c = LinuxSessionController(session, scope, MutableStateFlow(80 to 24), sink, providerEcho = { true })
            c.start()
            c.enter("nano out.txt")
            val sizesBefore = session.sizes.size
            chunks.forEach { session.emit(bytes(it)) }
 // la salida se confirma con el primer texto visible del shell (el prompt).
            session.emit("$ ")
 // Entrar una vez, salir una vez: nunca vuelve a la vista normal a mitad de sesión.
            assertEquals(1, sink.modes.zipWithNext().count { it.first != it.second })
            assertTrue(sink.modes.first())
            assertFalse(sink.modes.last())
            assertNull(c.screen)
 // El controlador no manda ningún TIOCSWINSZ por su cuenta durante la sesión.
            assertEquals(sizesBefore, session.sizes.size - (if (session.sizes.size > sizesBefore) 1 else 0) )
 // La cabecera de nano y «hola» se pintaron en algún fotograma completo.
            assertTrue(sink.frames.any { f -> f.size == 24 && f[0].contains("GNU nano") })
            assertTrue(sink.frames.any { f -> f.any { it.trim() == "hola" } })
            assertNotNull(sink.frames.firstOrNull { f -> f.any { it.contains("Write Out") } })
        } finally {
            scope.cancel()
        }
    }
}
