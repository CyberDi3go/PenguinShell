/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** TAB como en el PC, parte de la UI. */
class R6TabTest {

    private fun edit(r: TabResult) = r as TabResult.Edit

    @Test fun prefijoComun() {
        assertEquals("apt-", TabCompleter.commonPrefix(listOf("apt-get", "apt-cache", "apt-mark")))
        assertEquals("", TabCompleter.commonPrefix(listOf("a", "b")))
        assertEquals("", TabCompleter.commonPrefix(emptyList()))
    }

    @Test fun unCandidatoCompletaConEspacio() {
        val r = edit(TabCompleter.apply("apt ins", 7, listOf("install")))
        assertEquals("apt install ", r.text)
        assertEquals(12, r.cursor)
    }

    @Test fun directorioSinEspacio() {
        val r = edit(TabCompleter.apply("cd Doc", 6, listOf("Documents/")))
        assertEquals("cd Documents/", r.text)
    }

    @Test fun variosCompletanPrefijoComun() {
        val r = edit(TabCompleter.apply("apt", 3, listOf("apt-get", "apt-cache")))
        assertEquals("apt-", r.text)
        assertEquals(listOf("apt-get", "apt-cache"), r.ambiguous)
    }

    @Test fun variosSinAvanceSonAmbiguos() {
        val r = TabCompleter.apply("apt-", 4, listOf("apt-get", "apt-cache"))
        assertTrue(r is TabResult.Ambiguous)
    }

    @Test fun sinCandidatosNoCambiaNada() {
        assertEquals(TabResult.None, TabCompleter.apply("zz", 2, emptyList()))
    }

    @Test fun completaEnMedioDeLaLinea() {
        val r = edit(TabCompleter.apply("ls Doc | wc", 6, listOf("Documents/")))
        assertEquals("ls Documents/ | wc", r.text)
        assertEquals(13, r.cursor)
    }

    @Test fun palabraConEspacioEscapado() {
        val r = edit(TabCompleter.apply("cat my\\ f", 9, listOf("my file.txt")))
        assertEquals("cat my\\ file.txt ", r.text)
    }

 // ---- seguridad (QA): candidatos hostiles

    @Test fun candidatoConSustitucionDeOrdenSeEscapa() {
        val r = edit(TabCompleter.apply("cat ", 4, listOf("\$(touch /tmp/pwn)")))
        assertEquals("cat \\\$\\(touch\\ /tmp/pwn\\) ", r.text)
 // Al quitar los escapes como bash, vuelve a ser texto literal de un solo argumento.
        assertEquals("\$(touch /tmp/pwn)", ReadlineQuote.unquote(r.text.removePrefix("cat ").trimEnd()))
    }

    @Test fun candidatoConSaltoDeLineaNoRompeLaLinea() {
        val r = edit(TabCompleter.apply("rm ", 3, listOf("a\nrm -rf ~")))
        assertFalse(r.text.contains('\n'))
        assertFalse(r.text.contains('\r'))
        assertEquals("rm arm\\ -rf\\ ~ ", r.text)
    }

    @Test fun candidatoConAnsiSeLimpia() {
        val r = edit(TabCompleter.apply("ls ", 3, listOf("\u001B[31mred\u001B[0m.txt")))
        assertEquals("ls red.txt ", r.text)
        assertFalse(r.text.contains('\u001B'))
    }

    @Test fun especialesDeShellSeEscapan() {
        val q = ReadlineQuote.quote("a;b|c&d`e`'f\"g<h>i*j?k!l")
        assertEquals("a\\;b\\|c\\&d\\`e\\`\\'f\\\"g\\<h\\>i\\*j\\?k\\!l", q)
        assertEquals("\\#x", ReadlineQuote.quote("#x"))
        assertEquals("~/x", ReadlineQuote.quote("~/x"))
    }

    @Test fun controlesC1YBidiFuera() {
        val c = CandidateText.clean("a\u0085b\u009B31mc\u202Ed\u0007e\u007F")
        assertEquals("abcde", c)
    }

    @Test fun candidatosSoloDeControlSeDescartan() {
        assertEquals(TabResult.None, TabCompleter.apply("x", 1, listOf("\u001B[0m", "\n")))
    }

 // ---- columnas

    @Test fun columnasPorColumnasComoLs() {
        val rows = CompletionColumns.layout(listOf("aa", "bb", "cc", "dd", "ee"), 12)
 // ancho de columna 4 → 3 columnas, 2 filas, orden por columnas
        assertEquals(listOf("aa  cc  ee", "bb  dd"), rows)
    }

    @Test fun columnasUnaPorFilaSiNoCaben() {
        val rows = CompletionColumns.layout(listOf("aaaaaaaa", "bbbbbbbb"), 12)
        assertEquals(listOf("aaaaaaaa", "bbbbbbbb"), rows)
    }

    @Test fun columnasSaneadas() {
        val rows = CompletionColumns.layout(listOf("ok", "x\u001B[2J\ny", "\$(id)"), 40)
        val all = rows.joinToString("")
        assertFalse(all.contains('\u001B'))
        assertFalse(all.contains('\n'))
        assertTrue(all.contains("xy"))
        assertTrue(all.contains("\$(id)")) // se pinta como texto, nunca se ejecuta
    }

    @Test fun columnasCortanListasEnormes() {
        val rows = CompletionColumns.layout((1..1000).map { "f$it" }, 80)
        assertTrue(rows.last().startsWith("…"))
    }

 // ---- doble TAB y enrutado

    @Test fun dobleTabEn500ms() {
        val d = DoubleTab()
        assertFalse(d.press(1000, "ls"))
        assertTrue(d.press(1400, "ls"))
        assertFalse(d.press(1500, "ls"))
        assertFalse(d.press(2100, "ls"))
        assertFalse(d.press(2200, "cat"))
    }

    @Test fun enrutado() {
        assertEquals(TabTarget.SEND_TO_PTY, TabRouter.route(linuxOn = true, fullScreen = false, foregroundProgram = true))
        assertEquals(TabTarget.SEND_TO_PTY, TabRouter.route(linuxOn = true, fullScreen = true, foregroundProgram = false))
        assertEquals(TabTarget.COMPLETE, TabRouter.route(linuxOn = true, fullScreen = false, foregroundProgram = false))
        assertEquals(TabTarget.COMPLETE, TabRouter.route(linuxOn = false, fullScreen = false, foregroundProgram = false))
    }

    private class FakeHost(var t: String) : TabHost {
        var cur = t.length
        val lists = mutableListOf<List<String>>()
        override val text get() = t
        override val cursor get() = cur
        override val columns = 40
        override fun setInput(text: String, cursor: Int) { t = text; cur = cursor }
        override fun showList(rows: List<String>) { lists += rows }
    }

    private class FakeSource(val answer: List<String>) : CompletionSource {
        var calls = 0
        override suspend fun complete(line: String, cursor: Int): List<String> { calls++; return answer }
    }

    @Test fun controladorPrimerTabPrefijoDobleTabLista() = runBlocking {
        var t = 0L
        val host = FakeHost("apt")
        val c = TabController(FakeSource(listOf("apt-get", "apt-cache")), now = { t })
        c.press(host)
        assertEquals("apt-", host.t)
        assertTrue(host.lists.isEmpty())
        t = 300
        c.press(host)
        assertEquals("apt-", host.t)
        assertEquals(1, host.lists.size)
        assertEquals(listOf("apt-get    apt-cache"), host.lists[0])
    }

    @Test fun controladorNoListaConDosTabLentos() = runBlocking {
        var t = 0L
        val host = FakeHost("apt-")
        val c = TabController(FakeSource(listOf("apt-get", "apt-cache")), now = { t })
        c.press(host)
        t = 900
        c.press(host)
        assertTrue(host.lists.isEmpty())
    }

    @Test fun respuestaTardiaSeDescarta() = runBlocking {
        val host = FakeHost("ls")
        val src = object : CompletionSource {
            override suspend fun complete(line: String, cursor: Int): List<String> {
                host.t = "ls -la" // el usuario siguió escribiendo
                return listOf("lsblk")
            }
        }
        TabController(src).press(host)
        assertEquals("ls -la", host.t)
    }

    @Test fun sinFuenteTabComoAntes() {
        var legacy = 0
        var sent = 0
        val d = TabKeyDispatcher(
            launch = { runBlocking { it() } }, source = { null },
            linuxOn = { true }, fullScreen = { false }, foregroundProgram = { false },
            sendTab = { sent++ }, legacy = { legacy++ }, host = FakeHost("x"),
        )
        d.onTab()
        assertEquals(1, legacy)
        assertEquals(0, sent)
    }

    @Test fun conProgramaEnMarchaVaAlPtyYNoConsulta() {
        val src = FakeSource(listOf("x"))
        var sent = 0
        val d = TabKeyDispatcher(
            launch = { runBlocking { it() } }, source = { src },
            linuxOn = { true }, fullScreen = { false }, foregroundProgram = { true },
            sendTab = { sent++ }, legacy = { error("legacy") }, host = FakeHost("pri"),
        )
        d.onTab()
        assertEquals(1, sent)
        assertEquals(0, src.calls)
    }

    @Test fun conBashLibreCompletaSinMandarTab() {
        val src = FakeSource(listOf("print"))
        val host = FakeHost("pri")
        val d = TabKeyDispatcher(
            launch = { runBlocking { it() } }, source = { src },
            linuxOn = { true }, fullScreen = { false }, foregroundProgram = { false },
            sendTab = { error("no debe mandar \\t") }, legacy = { error("legacy") }, host = host,
        )
        d.onTab()
        assertEquals("print ", host.t)
    }
}
