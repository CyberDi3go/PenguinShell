/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.api.LinuxEvent
import org.nivoshell.penguinshell.api.LinuxPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Base64
import java.util.Collections

/**
 * el eco que ve la UI/el historial. readline apaga ECHO con bash libre en su prompt
 * (no es una contraseña); en cualquier otra fase manda el termios real.
 */
class R7EchoTest {
    @get:Rule val tmp = TemporaryFolder()

    private class FakeRaw : RawShell {
        override val pid = 200
        val writes: MutableList<String> = Collections.synchronizedList(mutableListOf())
        var echo: Boolean? = false // como bash en su prompt: readline lo apaga
        override fun write(text: String) { writes += text }
        override fun writeBytes(bytes: ByteArray) { writes += String(bytes, Charsets.UTF_8) }
        override fun echoEnabled() = echo
        override fun resize(cols: Int, rows: Int) = Unit
        override fun close() = Unit
    }

    private class FakeProbe : ProcProbe {
        override fun userBash(prootPid: Int) = 201
        override fun extraProcesses(known: Set<Int>): Int = 0
        override fun rootShell(userBash: Int): List<Int>? = null
    }

    private val raw = FakeRaw()
    private val events = mutableListOf<LinuxEvent>()
    private fun b64(s: String) = Base64.getEncoder().encodeToString(s.toByteArray())

    private fun free(): ShellController {
        val c = ShellController(raw, FakeProbe(), LinuxPrefs(File(tmp.root, "prefs")), "user", { "android" }, { true },
            object : ShellController.Listener { override fun onEvent(event: LinuxEvent) { events += event } }, clock = { 1_000_000L })
        c.start()
        val n = Regex("^ __tl_n=([0-9a-f]{32});").find(raw.writes[0])!!.groupValues[1]
        c.onRaw(" __tl_n=…\r\n")
        c.onRaw("\u001b]6973;$n;p;0;${b64("/home/user")}\u0007")
        assertEquals(LinuxPhase.FREE, c.state.phase)
        return c
    }

    @Test fun freeBashPromptReportsEffectiveEchoOnDespiteTermiosOff() {
        val c = free()
        raw.echo = false
        assertEquals(true, c.echoEnabled())
    }

    @Test fun runningProgramShowsRealTermiosState() {
        val c = free()
        c.write("cat\n") // la orden pasa a BUSY
        assertEquals(LinuxPhase.BUSY, c.state.phase)
        raw.echo = false // p. ej. un programa que apaga ECHO para pedir una contraseña
        assertEquals(false, c.echoEnabled())
        raw.echo = true
        assertEquals(true, c.echoEnabled())
        raw.echo = null // no se sabe: null (la UI y el historial lo tratan como no guardar)
        assertNull(c.echoEnabled())
    }

 /** tras `sudo` y hasta la siguiente marca, lo tecleado por adelantado es secreto aunque el eco siga puesto. */
    @Test fun sudoTypeAheadIsSecretUntilNextValidMark() {
        val c = free()
        c.write("sudo true\n")
        raw.echo = true // sudo aún no ha apagado el eco
        assertEquals(false, c.echoEnabled())
    }

    /** apt o ssh preguntan sí o no con el eco puesto: la respuesta se ve, y la contraseña que venga después no. */
    @Test fun aYesOrNoQuestionIsAnsweredInTheOpen() {
        for (question in listOf("¿Desea continuar? [S/n] ", "Do you want to continue? [Y/n] ",
            "Are you sure you want to continue connecting (yes/no/[fingerprint])? ")) {
            val c = free()
            c.write("sudo apt install nano\n")
            raw.echo = true
            c.onRaw("sudo apt install nano\r\n")
            assertEquals(false, c.echoEnabled())
            c.onRaw(question)
            assertEquals(question, true, c.echoEnabled())
            raw.echo = false
            assertEquals(false, c.echoEnabled())
            raw.echo = true
            c.onRaw("s\r\n")
            assertEquals(false, c.echoEnabled())
            raw.writes.clear()
        }
    }
}
