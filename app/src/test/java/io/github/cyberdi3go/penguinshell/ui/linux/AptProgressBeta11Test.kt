/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * salida real de `apt-get -o Dpkg::Progress-Fancy=1 install --reinstall tree` capturada con
 * script(1) en un pty de 80x24 (Debian 13, proot), más el cierre de apt (`ESC 7 ESC[0;24r ESC[24;0f
 * ESC[J ESC 8`) y un prompt. Región de desplazamiento, guardar/restaurar cursor y salto a la última fila.
 */
class AptProgressR11Test {
    private val stream = listOf(
        "\u000dReading package lists... 0%\u000d\u000dReading package lists... 0%\u000d\u000dReading package lists... 0%\u000d\u000dReading pack",
        "age lists... 96%\u000d\u000dReading package lists... 96%\u000d\u000dReading package lists... 96%\u000d\u000dReading package lists.",
        ".. 96%\u000d\u000dReading package lists... 99%\u000d\u000dReading package lists... 99%\u000d\u000dReading package lists... Done\u000d\u000d\u000a",
        "\u000dBuilding dependency tree... 0%\u000d\u000dBuilding dependency tree... 0%\u000d\u000dBuilding dependency tree... 50%\u000d\u000dBu",
        "ilding dependency tree... 50%\u000d\u000dBuilding dependency tree... Done\u000d\u000d\u000a\u000dReading state information... 0% \u000d",
        "\u000dReading state information... 1%\u000d\u000dReading state information... Done\u000d\u000d\u000aThe following NEW packages wil",
        "l be installed:\u000d\u000a  tree\u000d\u000a0 upgraded, 1 newly installed, 0 to remove and 3 not upgraded.\u000d\u000aNeed to get",
        " 59.4 kB of archives.\u000d\u000aAfter this operation, 132 kB of additional disk space will be used.\u000d\u000a\u000d0% [Wor",
        "king]\u000d            \u000dGet:1 http://deb.debian.org/debian stable/main amd64 tree amd64 2.2.1-1 [59.4 kB]",
        "\u000d\u000a\u000d18% [1 tree 13.0 kB/59.4 kB 22%]\u000d                                \u000d100% [Working]\u000d              \u000dF",
        "etched 59.4 kB in 0s (2049 kB/s)\u000d\u000a\u000a\u001b7\u001b[0;23r\u001b8\u001b[1ASelecting previously unselected package tree.\u000d\u000a(Re",
        "ading database ... \u000d(Reading database ... 5%\u000d(Reading database ... 10%\u000d(Reading database ... 15%\u000d(Re",
        "ading database ... 20%\u000d(Reading database ... 25%\u000d(Reading database ... 30%\u000d(Reading database ... 35%",
        "\u000d(Reading database ... 40%\u000d(Reading database ... 45%\u000d(Reading database ... 50%\u000d(Reading database ...",
        " 55%\u000d(Reading database ... 60%\u000d(Reading database ... 65%\u000d(Reading database ... 70%\u000d(Reading database",
        " ... 75%\u000d(Reading database ... 80%\u000d(Reading database ... 85%\u000d(Reading database ... 90%\u000d(Reading data",
        "base ... 95%\u000d(Reading database ... 100%\u000d(Reading database ... 7114 files and directories currently i",
        "nstalled.)\u000d\u000aPreparing to unpack .../tree_2.2.1-1_amd64.deb ...\u000d\u000a\u001b7\u001b[24;0f\u001b[42m\u001b[30mProgress: [  0%]\u001b",
        "[49m\u001b[39m [..........................................................] \u001b8\u001b7\u001b[24;0f\u001b[42m\u001b[30mProgress",
        ": [ 20%]\u001b[49m\u001b[39m [###########...............................................] \u001b8Unpacking tree (2.",
        "2.1-1) ...\u000d\u000a\u001b7\u001b[24;0f\u001b[42m\u001b[30mProgress: [ 40%]\u001b[49m\u001b[39m [#######################..................",
        ".................] \u001b8Setting up tree (2.2.1-1) ...\u000d\u000a\u001b7\u001b[24;0f\u001b[42m\u001b[30mProgress: [ 60%]\u001b[49m\u001b[39m [#",
        "#################################........................] \u001b8\u001b7\u001b[24;0f\u001b[42m\u001b[30mProgress: [ 80%]\u001b[49",
        "m\u001b[39m [##############################################............] \u001b8\u001b7\u001b[0;24r\u001b[24;0f\u001b[J\u001b8user@dev",
        ":~ \$ "
    ).joinToString("")

    private fun run(chunk: Int): Triple<List<String>, String, List<String>> {
        val status = ArrayList<String>()
        val stripper = AnsiStripper(markers = true, onStatus = { status += it })
        val asm = SessionLineAssembler().also { it.cols = 80 }
        val done = ArrayList<String>()
        var cur = ""
        var i = 0
        while (i < stream.length) {
            val c = asm.feed(stripper.feed(stream.substring(i, minOf(stream.length, i + chunk))))
            done += c.completed
            cur = c.current
            i += chunk
        }
        return Triple(done, cur, status)
    }

    @Test fun noSePierdeNadaNiSeMezclaLaBarra() {
        for (chunk in listOf(1, 3, 7, 64, 100000)) {
            val (done, cur, status) = run(chunk)
            val all = done.joinToString("\n")
            for (want in listOf(
                "Selecting previously unselected package tree.",
                "(Reading database ... 7114 files and directories currently installed.)",
                "Preparing to unpack .../tree_2.2.1-1_amd64.deb ...",
                "Unpacking tree (2.2.1-1) ...",
                "Setting up tree (2.2.1-1) ...",
            )) assertTrue("chunk $chunk: falta «$want» en:\n$all", done.contains(want))
            assertFalse("chunk $chunk: barra en el flujo:\n$all", all.contains("Progress:") || all.contains("[#") || all.contains("[ ]"))
            assertFalse(all.contains("(R(Reading"))
            assertEquals("user@dev:~ \$ ", cur)
            assertTrue(status.any { it.startsWith("Progress: [ 20%]") })
        }
    }

    @Test fun regionYGuardadoSinBarraNoTocanElTexto() {
        val s = AnsiStripper(markers = true)
        assertEquals("ab", s.feed("a\u001b7\u001b[0;23r\u001b8b"))
        assertEquals("xy", s.feed("x\u001b[sy\u001b[u"))
        assertEquals("q", s.feed("\u001b[rq"))
    }

    @Test fun barraSinRestaurarNoSeComeLaSalida() {
        val s = AnsiStripper(markers = true)
 // ESC 7 + salto + texto y un salto de línea sin ESC 8: no era una barra; el texto vuelve al flujo.
        assertEquals("hola mundo\nsigue", s.feed("\u001b7\u001b[24;0fhola mundo\nsigue"))
        val t = AnsiStripper(markers = true)
        val long = "x".repeat(AnsiStripper.MAX_STATUS + 10)
        assertEquals(long, t.feed("\u001b7\u001b[24;1H$long"))
    }

    @Test fun sinMarcasComoAntes() {
        assertEquals("Progress: [ 3%] ok", AnsiStripper.strip("\u001b7\u001b[24;0fProgress: [ 3%]\u001b8 ok"))
    }

 /** el `\n` suelto que apt deja antes de fijar la región no deja líneas en blanco; el resto de la salida sigue igual. */
    @Test fun noQuedanLineasEnBlancoDondeEstabaLaBarra() {
        for (chunk in listOf(1, 3, 7, 64, 100000)) {
            val (done, _, _) = run(chunk)
            val i = done.indexOf("Selecting previously unselected package tree.")
            assertTrue(i > 0)
            assertFalse("chunk $chunk: línea en blanco antes de «Selecting»: ${done.take(i + 1)}", done[i - 1].isEmpty())
        }
    }

    @Test fun lineasEnBlancoRealesSeConservan() {
        val s = AnsiStripper(markers = true)
        assertEquals("a\n\nb\n", s.feed("a\n\nb\n").let { it + s.feed("x").take(0) })
        val t = AnsiStripper(markers = true)
        assertEquals("a\n\nx", t.feed("a\n\n") + t.feed("x")) // la retenida sale al llegar texto
        val u = AnsiStripper(markers = true)
        assertEquals("a\n\n\u0003x", u.feed("a\n\n\u001b[1Ax").let { it }.replace("\u0003", "\u0003")) // sin región no se descarta
    }
}
