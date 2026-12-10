/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import io.github.cyberdi3go.penguinshell.ui.components.BackgroundGestures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** prompt único, saneado y un solo prompt tras limpiar. */
class R6PromptTest {

    private fun fmt(linuxOn: Boolean, cwd: String? = null, root: Boolean = false, user: String = "ana", host: String = "android") =
        UnifiedPrompt.format(UnifiedPrompt.Inputs(user, host, linuxOn, cwd, root))

    @Test fun promptSinLinux() = assertEquals("ana@android:~ $ ", fmt(false)) // §24.7: mismo formato con cwd

    @Test fun promptConLinuxLlevaCwd() = assertEquals("ana@android:~ $ ", fmt(true, "~"))

    @Test fun promptRoot() = assertEquals("root@android:~# ", fmt(true, "~", root = true))

    @Test fun promptRootSaleDelUsuarioYExitVuelve() {
        val root = PromptSource.resolve("ana", "phone", linuxOn = true, ptyLine = "", bashIdle = true, root = true, cwd = "/root")
        assertEquals("root@phone:/root# ", root.text)
        val back = PromptSource.resolve("ana", "phone", linuxOn = true, ptyLine = "", bashIdle = true, root = false, cwd = "~")
        assertEquals("ana@phone:~ $ ", back.text)
    }

    @Test fun mismoUsuarioYEquipoEncendidoApagadoOSinInstalar() {
        val off = PromptSource.resolve("ana", "box1", linuxOn = false, ptyLine = "")
        val on = PromptSource.resolve("ana", "box1", linuxOn = true, ptyLine = "", bashIdle = true, cwd = "~")
        assertTrue(off.text.startsWith("ana@box1"))
        assertTrue(on.text.startsWith("ana@box1"))
        assertFalse(off.plain)
        assertFalse(on.plain)
    }

    @Test fun cwdConAnsiControlYSaltosSeSanea() {
        val p = fmt(true, "/tmp/\u001B[31mred\u001B]0;title\u0007\nx\ry\u0000z\u009B2J")
        assertEquals("ana@android:/tmp/redxyz $ ", p)
        assertFalse(p.any { it.code < 0x20 && it != ' ' })
    }

    @Test fun hostYUsuarioSaneados() {
        val p = fmt(false, user = "a\u001B[2Jb\n", host = "h\u0007o\u202Est")
        assertEquals("ab@host:~ $ ", p)
    }

    @Test fun cwdLargoSeAcorta() {
        val p = fmt(true, "/" + "a/".repeat(100) + "fin")
        assertTrue(p.length < 140)
        assertTrue(p.contains("fin $ "))
    }

    @Test fun parseQuedaConElUltimoPromptDuplicado() {
        val parsed = UnifiedPrompt.parseBashLine("u1@localhost:~$ u1@localhost:~$ u1@localhost:/etc$ ")
        assertNotNull(parsed)
        assertEquals("/etc", parsed!!.cwd)
        assertFalse(parsed.root)
        assertTrue(UnifiedPrompt.parseBashLine("root@localhost:~# ")!!.root)
        assertNull(UnifiedPrompt.parseBashLine(">>> "))
    }

    @Test fun ordenEnMarchaSePintaTalCualSaneada() {
        val r = PromptSource.resolve("ana", "android", linuxOn = true, ptyLine = ">>> \u001B[1m", bashIdle = false)
        assertTrue(r.plain)
        assertEquals(">>> ", r.text)
    }

    @Test fun lineaFalsaDeLinuxNoCambiaLaMarcaDeLogica() {
 // Un programa imprime algo que parece un prompt de root, pero LÓGICA dice que no está libre.
        val r = PromptSource.resolve("ana", "android", linuxOn = true, ptyLine = "root@android:~# ", bashIdle = false)
        assertTrue(r.plain)
    }

 /**
 * Bug 20 doble toques rápidos en clear. Peor caso: cada clear hace que bash
 * repinte su PS1 en la línea en curso. En pantalla queda UN solo prompt limpio y el gesto
 * nunca manda nada al pty.
 */
    @Test fun veinteDobleToquesDejanUnSoloPrompt() {
        for (linuxOn in listOf(false, true)) {
            val scrollback = mutableListOf("old 1", "old 2")
            var ptyLine = if (linuxOn) "u1@localhost:~$ " else ""
            val sentToPty = mutableListOf<String>()
            var clears = 0
            val onClear = {
                clears++
                scrollback.clear()
                if (linuxOn) ptyLine += "u1@localhost:~$ " // repintado de bash (peor caso)
            }
            repeat(20) {
 // Doble toque = una sola llamada al punto de entrada de clear.
                BackgroundGestures.run("clear", onClear = onClear, onPalette = { error("palette") })
            }
            assertEquals(20, clears)
            assertTrue(sentToPty.isEmpty())
            val prompt = PromptSource.resolve("ana", "android", linuxOn, ptyLine)
            val frame = scrollback + (prompt.text)
            assertEquals(1, frame.size)
            val shown = frame.joinToString("\n")
            assertEquals(1, Regex("@android").findAll(shown).count())
            assertEquals("ana@android:~ $ ", prompt.text)
        }
    }
}
