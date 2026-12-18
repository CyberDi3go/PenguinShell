/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

import org.nivoshell.penguinshell.api.ShellSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.random.Random

/**
 * nano/vim. Capturas reales (nano 8.4 y vim 9.1 de Debian, TERM=xterm-256color, 40x20 →
 * 40x12 → 40x20 → 97x31) en `resources//` (nano.chunks, vim.chunks), y un modelo de nano que responde a SIGWINCH
 * como ncurses (`ESC[?1049l` … `ESC[?1049h` + redibujado).
 */
class R25TuiTest {
    private val exec = Executors.newSingleThreadExecutor()
    private val scope = CoroutineScope(SupervisorJob() + exec.asCoroutineDispatcher())

    @After fun tearDown() { scope.cancel(); exec.shutdownNow() }

 // ---------------------------------------------------------------- capturas reales, solo parser

    @Test fun capturasRealesSinExcepcionesConCualquierTroceo() {
        val rnd = Random(25)
        for (name in listOf("nano", "vim")) {
            val evs = TuiReplay.load(name)
            repeat(40) {
 // Trozos al azar: cortan secuencias ESC y caracteres UTF-8 por la mitad.
                val r = TuiReplay.run(evs) { b ->
                    val out = ArrayList<ByteArray>(); var i = 0
                    while (i < b.size) { val n = rnd.nextInt(1, 9); out += b.copyOfRange(i, minOf(b.size, i + n)); i += n }
                    out
                }
                assertTrue("$name: sale de la pantalla completa", r.exitedAlt)
            }
        }
    }

    @Test fun nanoRealPantallaFinalCorrecta() {
        val r = TuiReplay.run(TuiReplay.load("nano"))
        val last = r.lastAlt!!
        assertEquals(31, last.size)
        // Captura de nano 8.4 con --ignorercfiles en el terminal de 97 columnas.
        assertEquals("GNU nano 8.4 prueba.txt Modified", last[0].trim().replace(Regex(" +"), " "))
        assertEquals("hola mundo áé €", last[1])
 // El aviso de guardar se pintó entero en algún fotograma de 97x31 (nano lo borra al salir).
        assertTrue(r.frames.filterNotNull().any { f -> f.size == 31 && f.any { it.startsWith("Save modified buffer?") } })
    }

    @Test fun vimRealPantallaFinalCorrecta() {
        val r = TuiReplay.run(TuiReplay.load("vim"))
        assertEquals(31, r.lastAlt!!.size)
 // Fotograma completo de 97x31 tras el último redimensionado (vim limpia parte al salir).
        assertTrue(r.frames.filterNotNull().any { f ->
            f.size == 31 && f[0] == "hola mundo áé €" && f[1] == "" && f[2] == "~" && f[30].trim().endsWith("All")
        })
    }

    @Test fun nanoRealHaceSalirYEntrarAlRedimensionar() {
 // La evidencia: nano 8.4 manda 1049l + 1049h en cada SIGWINCH (a veces en dos lecturas).
        val bytes = TuiReplay.load("nano").filterIsInstance<TuiReplay.Ev.Data>().fold(ByteArray(0)) { a, e -> a + e.bytes }
        val s = String(bytes, Charsets.UTF_8)
        assertEquals(4, Regex("\u001B\\[\\?1049h").findAll(s).count())
        assertEquals(4, Regex("\u001B\\[\\?1049l").findAll(s).count())
    }

    @Test fun parserAguantaSecuenciasRarasYResizeConcurrente() {
        val s = VtScreen(40, 20)
        val rnd = Random(7)
        val pieces = listOf(
            "\u001B[-5A", "\u001B[99999999999B", "\u001B[-3@", "\u001B[-2P", "\u001B[2147483647X", "\u001B[?1h\u001B=",
            "\u001B[5;3r", "\u001B[L", "\u001B[3M", "\u001B[?2004h", "\u001B[>c", "\u001B[c", "\u001B[6n", "\u001B]11;?\u0007",
            "\u001BP+q544e\u001B\\", "\u001B[38;2;1;2;3m", "\u001B[38;5;250m", "\u001B[48:2:1:2:3m", "\u001B[b", "\u001B[3J",
            "\u001B[0%m", "\u001B[>4;2m", "\u001B[22;0;0t", "\uD83D\uDE00", "é", "\t", "\r\n", "x".repeat(50), "\u001B[200;300H",
            "\u001BM", "\u001BD", "\u001BE", "\u001B7", "\u001B8", "\u001B[s", "\u001B[u", "\u001B[?25l", "\u001B[?25h",
        )
        val stop = java.util.concurrent.atomic.AtomicBoolean(false)
        val errors = CopyOnWriteArrayList<Throwable>()
        val reader = Thread {
            while (!stop.get()) runCatching { val snap = s.snapshot(); snap.mapRows { snap.rowText(it) } }.onFailure { errors += it }
        }
        reader.start()
        try {
            repeat(20_000) {
                if (it % 97 == 0) s.resize(rnd.nextInt(1, 120), rnd.nextInt(1, 60))
                s.feed(pieces[rnd.nextInt(pieces.size)])
            }
        } finally { stop.set(true); reader.join() }
        assertTrue(errors.toString(), errors.isEmpty())
    }

    @Test fun ed3NoBorraLaPantallaVisible() {
        val s = VtScreen(10, 3)
        s.feed("hola\u001B[3J")
        assertEquals("hola", s.rowText(0))
        s.feed("\u001B[2J")
        assertTrue(s.isBlank())
    }

 // ---------------------------------------------------------------- controlador con un nano simulado

 /** Responde a cada cambio de tamaño como nano/ncurses: sale y vuelve a entrar (dos lecturas) y redibuja. */
    private class NanoPty : ShellSession {
        val ch = Channel<String>(Channel.UNLIMITED)
        override val output = ch.receiveAsFlow()
        val running = MutableStateFlow(true)
        override val isRunning: StateFlow<Boolean> = running
        val resizes = CopyOnWriteArrayList<Pair<Int, Int>>()
        var size = 30 to 15
        var inNano = false
        override fun write(text: String) {}
        override fun close() { running.value = false }
        override fun resize(cols: Int, rows: Int) {
            resizes += cols to rows
            if ((cols to rows) == size) return
            size = cols to rows
            if (inNano && resizes.size < 60) {
                ch.trySend("\u001B[${rows};1H\u001B[?1049l\u001B[23;0;0t\r\u001B[?1l\u001B>")
                ch.trySend("\u001B[?1049h\u001B[22;0;0t\u001B[1;${rows}r\u001B[H\u001B[2J")
                ch.trySend(nanoScreen(rows))
            }
        }
        fun nanoScreen(rows: Int) = "\u001B[H\u001B[7m  GNU nano 7.2   x.txt\u001B[m\r\u001B[2dtexto\u001B[${rows - 1};1H^G Help\r\n^X Exit\u001B[2;6H"
    }

    private class Sink : LinuxSessionController.Sink {
        val screens = CopyOnWriteArrayList<List<String>?>()
        override fun onOutput(chunk: LineChunk) {}
        override fun onEnded(lastLine: String?) {}
        override fun onScreen(screen: VtScreen?) { screens += screen?.let { s -> s.mapRows { s.rowText(it) } } }
    }

    private fun settle(ms: Long = 700) = Thread.sleep(ms)

    @Test fun resizeDeNanoSinBucleNiSaltosALaVistaNormal() {
        val pty = NanoPty()
        val sink = Sink()
        val c = LinuxSessionController(pty, scope, MutableStateFlow(30 to 15), sink)
        c.start()
        settle(200)
        pty.inNano = true
        pty.ch.trySend("\u001B[?1049h\u001B[1;15r\u001B[H\u001B[2J" + pty.nanoScreen(15))
        settle(200)
 // La vista de pantalla completa mide otro tamaño (otra altura de línea y la fila de teclas).
        exec.submit { c.resizeScreen(40, 18) }.get()
        settle()
 // cada salida devolvía el pty a 30x15 y cada entrada a 40x18: decenas de SIGWINCH.
        val afterOpen = pty.resizes.drop(1) // el primero es el de la vista normal al arrancar
        assertTrue("resizes: $afterOpen", afterOpen.size <= 2)
        assertFalse("nunca vuelve a la vista normal durante nano", sink.screens.any { it == null })
        val last = sink.screens.last()!!
        assertEquals(18, last.size)
        assertTrue(last[0].startsWith("  GNU nano"))
 // Ninguna pantalla en blanco publicada después de tener contenido.
        val firstContent = sink.screens.indexOfFirst { it != null && it.any { r -> r.isNotEmpty() } }
        assertTrue(sink.screens.drop(firstContent).none { it != null && it.all { r -> r.isEmpty() } })
 // Salida real: vuelve la vista normal y el tamaño normal del pty.
        pty.inNano = false
        pty.ch.trySend("\u001B[18;1H\u001B[?1049l\r\u001B[?1l\u001B>")
        pty.ch.trySend("user@host:~$ ")
        settle(400)
        assertEquals(null, sink.screens.last())
        assertEquals(30 to 15, pty.resizes.last())
        assertNotNull(c.lastTuiEvent)
    }

    @Test fun salidaRealSinMasSalidaSeCierraPorTiempo() {
        val pty = NanoPty()
        val sink = Sink()
        val c = LinuxSessionController(pty, scope, MutableStateFlow(30 to 15), sink)
        c.start()
        settle(200)
        pty.ch.trySend("\u001B[?1049h\u001B[H\u001B[2Jhola")
        settle(200)
        pty.ch.trySend("\u001B[?1049l")
        settle(LinuxSessionController.REENTER_GRACE_MS + 300)
        assertEquals(null, sink.screens.last())
    }
}
