/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** tras morir la app, la sesión Linux arranca limpia, sin tocar nada que no sea nuestro. */
class LinuxRecoveryTest {
    private val root = Files.createTempDirectory("rec").toFile()
    private val proc = File(root, "proc").apply { mkdirs() }
    private val linux = File(root, "linux").apply { mkdirs() }
    private val tmp = File(root, "tmp").apply { mkdirs() }
    @After fun tearDown() { root.deleteRecursively() }

    private fun p(pid: Int, ppid: Int, uid: Int = 10123, state: Char = 'S', name: String = "x") {
        val d = File(proc, "$pid").apply { mkdirs() }
        File(d, "status").writeText("Name:\t$name\nState:\t$state (x)\nPPid:\t$ppid\nUid:\t$uid\t$uid\t$uid\t$uid\n")
        File(d, "cmdline").writeBytes("$name\u0000".toByteArray())
        File(d, "stat").writeText("$pid ($name) $state $ppid $pid $pid 0 -1 0")
    }

    @Test fun primeraVezNoHayAvisoYQuedaLaMarca() {
        val killed = mutableListOf<Int>()
        assertNull(LinuxRecovery.beforeStart(linux, tmp, 10123, 50, ProcScan(proc)) { pid, _ -> killed += pid })
        assertTrue(LinuxRecovery.wasUnclean(linux))
        assertTrue(killed.isEmpty())
        LinuxRecovery.markStopped(linux)
        assertFalse(LinuxRecovery.wasUnclean(linux))
    }

    @Test fun trasUnaMuerteSucciaSeMatanSoloHuerfanosPropiosYSeLimpiaLaTemporal() {
        p(50, 700)                       // la app (padre = zygote)
        p(60, 1, name = "nano")         // huérfano nuestro → muere
        p(61, 1, state = 'Z')            // zombi → no
        p(62, 1, uid = 10999)            // de otra app → no
        p(63, 60)                        // hijo de un proceso nuestro, no huérfano → no
        File(tmp, "proot-123").mkdirs(); File(tmp, "proot-123/x").writeText("x"); File(tmp, "f").writeText("y")
        LinuxRecovery.markRunning(linux) // la anterior no terminó bien
        val killed = mutableListOf<Pair<Int, Int>>()
        val msg = LinuxRecovery.beforeStart(linux, tmp, 10123, 50, ProcScan(proc)) { pid, sig -> killed += pid to sig }
        assertEquals(LinuxRecovery.NOTICE, msg)
        assertEquals(listOf(60 to 9), killed)
        assertTrue(tmp.listFiles()!!.isEmpty())
        assertTrue(LinuxRecovery.wasUnclean(linux)) // la nueva sesión ya está marcada en marcha
    }

    @Test fun cleanTmpNoSigueUnSymlinkDentroDeUnaSubcarpeta() {
        val outside = File(root, "outside").apply { mkdirs(); File(this, "keep.txt").writeText("keep") }
        val sub = File(tmp, "sub").apply { mkdirs() }
        Files.createSymbolicLink(File(sub, "link").toPath(), outside.toPath())
        File(tmp, "plain.txt").writeText("x")
        assertEquals(2, LinuxRecovery.cleanTmp(tmp))
        assertTrue(tmp.listFiles().isNullOrEmpty() || tmp.listFiles()!!.isEmpty())
        assertTrue("el destino del enlace no se toca", File(outside, "keep.txt").isFile)
        assertEquals("keep", File(outside, "keep.txt").readText())
    }
}

/** el aviso «no instalado» de los programas habituales (solo un mensaje; nunca instala ni ejecuta). */
class NotFoundProfileTest {
    private val txt = Bootstrap.NOTFOUND_PROFILE

    @Test fun textoSinMarcadoresYSoloMensajes() {
        assertFalse(txt.contains('¤'))
        assertTrue(txt.contains("command_not_found_handle()"))
        assertTrue(txt.contains("sudo apt install"))
        for (n in listOf("nano", "vim", "less", "git", "python3", "htop", "man-db", "openssh-client")) assertTrue(n, txt.contains(n))
 // Nada que ejecute apt ni descargue por su cuenta.
        assertFalse(txt.contains("apt-get"))
        assertFalse(Regex("(?m)^\\s*(sudo|apt)\\b").containsMatchIn(txt))
    }

    @Test fun bashLoAceptaYMuestraElPaquete() {
        val bash = File("/bin/bash").takeIf { it.exists() } ?: File("/usr/bin/bash").takeIf { it.exists() }
        org.junit.Assume.assumeTrue(bash != null)
        val f = Files.createTempFile("nf", ".sh").toFile().apply { writeText(txt); deleteOnExit() }
        fun run(cmd: String): Pair<Int, String> {
            val p = ProcessBuilder(bash!!.path, "-c", "source ${f.path}; PATH=/nonexistent; $cmd").redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText(); return p.waitFor() to out.trim()
        }
        assertEquals(127 to "nano: no está instalado. Instálalo con: sudo apt install nano (o con un perfil: tl-setup list)", run("nano"))
        assertEquals(127 to "vi: no está instalado. Instálalo con: sudo apt install vim (o con un perfil: tl-setup list)", run("vi"))
        assertEquals(127 to "bash: zzz-no: orden no encontrada", run("zzz-no"))
    }
}
