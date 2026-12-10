/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** la señal de emergencia solo va al grupo en primer plano, nunca a la shell ni a proot. */
class ForegroundSignalTest {
    private val root = Files.createTempDirectory("proc").toFile()
    @After fun tearDown() { root.deleteRecursively() }

    private fun proc(pid: Int, ppid: Int, name: String, tpgid: Int, uid: Int = 10123, state: Char = 'S') {
        val d = File(root, pid.toString()).apply { mkdirs() }
        File(d, "status").writeText("Name:\t$name\nState:\t$state (x)\nPPid:\t$ppid\nUid:\t$uid\t$uid\t$uid\t$uid\n")
        File(d, "cmdline").writeBytes("$name\u0000".toByteArray())
        File(d, "stat").writeText("$pid ($name) $state $ppid $pid $pid 34816 $tpgid 0")
    }

    private val sent = mutableListOf<Pair<Int, Int>>()
    private fun send(prootPid: Int, sig: Int) = ForegroundSignal.send(prootPid, sig, ProcScan(root)) { p, s -> sent += p to s }

    @Test fun vaSoloAlGrupoDeNano() {
        proc(100, 1, "proot", tpgid = 300)
        proc(200, 100, "bash", tpgid = 300)
        proc(300, 200, "nano", tpgid = 300)
        assertTrue(send(100, 15))
        assertTrue(send(100, 9))
        assertEquals(listOf(-300 to 15, -300 to 9), sent)
    }

    @Test fun nuncaALaShellNiAProotNiConSenalesRaras() {
        proc(100, 1, "proot", tpgid = 200)
        proc(200, 100, "bash", tpgid = 200) // la shell está en primer plano: nada que parar
        assertFalse(send(100, 15))
        assertFalse(send(100, 9))
        proc(101, 1, "proot", tpgid = 101)
        assertFalse(send(101, 9))
        proc(300, 200, "nano", tpgid = 300)
        proc(100, 1, "proot", tpgid = 300)
        assertFalse(send(100, 1)) // SIGHUP no está permitido
        assertFalse(send(100, 0))
        assertFalse(send(1, 9))
        assertFalse(send(999, 9)) // no existe
        assertTrue(sent.isEmpty())
    }

    @Test fun noSeSenalaGruposDeOtroUidNiZombis() {
        proc(100, 1, "proot", tpgid = 300)
        proc(200, 100, "bash", tpgid = 300)
        proc(300, 200, "nano", tpgid = 300, uid = 0)
        assertFalse(send(100, 15))
        proc(300, 200, "nano", tpgid = 300, state = 'Z')
        assertFalse(send(100, 15))
        assertTrue(sent.isEmpty())
    }
}
