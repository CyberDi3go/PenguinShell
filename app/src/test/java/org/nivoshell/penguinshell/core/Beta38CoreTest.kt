package org.nivoshell.penguinshell.core

import org.nivoshell.penguinshell.api.LinuxProvider
import org.nivoshell.penguinshell.api.NoLinuxProvider
import org.nivoshell.penguinshell.api.ShellSession
import org.nivoshell.penguinshell.ui.linux.VtScreen
import org.nivoshell.penguinshell.ui.tabs.TabsController
import org.nivoshell.penguinshell.ui.terminal.ExtraKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** pestañas (reglas, controlador, scrollback) y enlaces solo http/https. */
class R38CoreTest {

 // ---------------------------------------------------------------- TabRules
    @Test fun ordenesTab() {
        assertEquals(TabRules.Cmd.List, TabRules.parse(emptyList()))
        assertEquals(TabRules.Cmd.List, TabRules.parse(listOf("list")))
        assertEquals(TabRules.Cmd.New, TabRules.parse(listOf("new")))
        assertEquals(TabRules.Cmd.Next, TabRules.parse(listOf("next")))
        assertEquals(TabRules.Cmd.Close(null), TabRules.parse(listOf("close")))
        assertEquals(TabRules.Cmd.Close(3), TabRules.parse(listOf("close", "3")))
        assertEquals(TabRules.Cmd.Go(2), TabRules.parse(listOf("2")))
        assertTrue(TabRules.parse(listOf("9")) is TabRules.Cmd.Bad)
        assertTrue(TabRules.parse(listOf("close", "x")) is TabRules.Cmd.Bad)
        assertTrue(TabRules.parse(listOf("foo")) is TabRules.Cmd.Bad)
    }

    @Test fun indicadorYCerrarSoloConVarias() {
        assertNull(TabRules.indicator(0, 1))
        assertEquals("2/3", TabRules.indicator(1, 3))
        assertFalse(TabRules.showClose(0, 1))
        assertFalse("la 1 no se cierra", TabRules.showClose(0, 3))
        assertTrue(TabRules.showClose(2, 3))
        assertTrue(TabRules.canAdd(7))
        assertFalse(TabRules.canAdd(8))
        assertEquals(0, TabRules.next(2, 3))
    }

    @Test fun indiceTrasCerrar() {
        assertEquals(0, TabRules.afterClose(1, 1, 2))
        assertEquals(1, TabRules.afterClose(2, 2, 3))
        assertEquals(1, TabRules.afterClose(2, 1, 3))
        assertEquals(1, TabRules.afterClose(1, 2, 3))
        assertEquals(2, TabRules.freeSlot(emptySet()))
        assertEquals(3, TabRules.freeSlot(setOf(2, 4)))
    }

    @Test fun promptOcioso() {
        assertTrue(TabRules.looksIdle("user@localhost:~$", 18))
        assertTrue(TabRules.looksIdle("root@localhost:/# ", 18))
        assertFalse(TabRules.looksIdle("user@localhost:~$ top", 22))
        assertFalse(TabRules.looksIdle("  PID USER", 3))
        assertFalse(TabRules.looksIdle("", 0))
    }

 // ---------------------------------------------------------------- controlador con sesiones falsas
    private class FakeSession : ShellSession {
        val ch = Channel<String>(Channel.UNLIMITED)
        val written = StringBuilder()
        var closed = false
        var size = 0 to 0
        override val output: Flow<String> = ch.receiveAsFlow()
        override fun write(text: String) { written.append(text) }
        override fun resize(cols: Int, rows: Int) { size = cols to rows }
        override val isRunning: StateFlow<Boolean> = MutableStateFlow(true)
        override fun close() { closed = true; ch.close() }
    }

    private class FakeProvider(var reason: String? = null) : LinuxProvider by NoLinuxProvider {
        val sessions = mutableListOf<FakeSession>()
        val slots = mutableListOf<Int>()
        override fun tabUnavailableReason(): String? = reason
        override fun openTab(index: Int, cols: Int, rows: Int): ShellSession? {
            slots += index
            return FakeSession().also { it.size = cols to rows; sessions += it }
        }
    }

    private fun controller(p: FakeProvider, haptics: MutableList<HapticPolicy.Kind> = mutableListOf()) =
        TabsController(CoroutineScope(Dispatchers.Unconfined), { p }, { haptics += it }, Dispatchers.Unconfined, Dispatchers.Unconfined)

    @Test fun abrirCambiarYCerrarPestanas() {
        val p = FakeProvider()
        val h = mutableListOf<HapticPolicy.Kind>()
        val c = controller(p, h)
        assertEquals(1, c.total)
        assertNull(c.newTab())
        assertEquals(2, c.total)
        assertEquals(1, c.index)
        val t = c.current!!
        c.onSize(t, 60, 20)
        assertEquals(listOf(2), p.slots)
        assertEquals(60 to 20, p.sessions[0].size)
        p.sessions[0].ch.trySend("hola\r\nuser@localhost:~$ ")
        assertTrue(t.screen.rowText(0).startsWith("hola"))
        c.rawInput("l"); c.rawInput("\r")
        assertEquals("l\r", p.sessions[0].written.toString())
        c.extraKey(ExtraKey.UP)
        assertTrue(p.sessions[0].written.endsWith("\u001B[A"))
        c.extraKey(ExtraKey.CTRL); c.rawInput("c")
        assertTrue(p.sessions[0].written.endsWith("\u0003"))
        assertEquals("* 2  debian", c.list().lines()[1])
        c.select(0)
        assertNull(c.current)
        c.next()
        assertEquals(1, c.index)
 // En el prompt: «×» cierra a la primera.
        c.closeButton()
        assertEquals(1, c.total)
        assertEquals(0, c.index)
        assertTrue(p.sessions[0].closed)
        assertTrue(h.contains(HapticPolicy.Kind.Execute))
    }

    @Test fun cerrarConProgramaEnMarchaPideSegundaPulsacion() {
        val p = FakeProvider()
        val c = controller(p)
        c.newTab()
        val t = c.current!!
        c.onSize(t, 40, 10)
        p.sessions[0].ch.trySend("top - 10:00 up 1 day")
        c.closeButton()
        assertTrue(c.closeArmed)
        assertEquals(2, c.total)
        c.closeButton()
        assertEquals(1, c.total)
    }

    @Test fun salirDeBashCierraLaPestana() {
        val p = FakeProvider()
        val c = controller(p)
        c.newTab(); c.newTab()
        c.onSize(c.tabs[0], 40, 10); c.onSize(c.tabs[1], 40, 10)
        assertEquals(listOf(2, 3), p.slots)
        assertEquals(2, c.index)
        p.sessions[1].ch.close()
        assertEquals(2, c.total)
        assertEquals(1, c.index)
    }

    @Test fun limiteYMotivos() {
        val p = FakeProvider()
        val c = controller(p)
        repeat(TabRules.MAX - 1) { assertNull(c.newTab()) }
        assertEquals(TabRules.MAX, c.total)
        assertEquals("tab: no caben más (máximo 8 pestañas)", c.newTab())
        val q = FakeProvider(reason = "tab: instala Debian primero ('linux install')")
        assertEquals("tab: instala Debian primero ('linux install')", controller(q).newTab())
        assertEquals("tab: la pestaña 1 es la terminal principal ('exit' sale de Linux ahí)", c.close(0))
        assertEquals("tab: no existe la pestaña 3 (hay 2)" , controller(p).also { it.newTab() }.command(listOf("3")).first)
    }

    @Test fun sinLinuxNoHayPestanas() {
        assertEquals("tab: las pestañas de Debian necesitan Linux (versión completa)", NoLinuxProvider.tabUnavailableReason())
        assertNull(NoLinuxProvider.openTab(2, 80, 24))
    }

 // ---------------------------------------------------------------- VtScreen con scrollback
    @Test fun scrollbackSoloEnPestanas() {
        val plain = VtScreen(10, 3)
        repeat(6) { plain.feed("l$it\r\n") }
        assertEquals(0, plain.historySize())
        val s = VtScreen(10, 3).also { it.historyLimit = 4 }
        repeat(8) { s.feed("l$it\r\n") }
        assertEquals(4, s.historySize())
        assertEquals(2L, s.historyDropped)
        assertEquals("l2", String(s.historyRow(0)!!.first).trimEnd())
    }

    @Test fun pantallaAlternativaRestaura() {
        val s = VtScreen(10, 3).also { it.historyLimit = 10 }
        s.feed("prompt$ ")
        s.feed("\u001B[?1049h")
        assertEquals("", s.rowText(0))
        s.feed("nano\r\nx\r\ny\r\nz")
        assertEquals("pantalla alternativa no llena el scrollback", 0, s.historySize())
        s.feed("\u001B[?1049l")
        assertEquals("prompt$", s.rowText(0))
 // Sin scrollback (pestaña 1), 1049 se ignora como antes.
        val t = VtScreen(10, 3)
        t.feed("a\u001B[?1049h")
        assertEquals("a", t.rowText(0))
    }

    @Test fun encogerLaRejillaMandaFilasAlScrollback() {
        val s = VtScreen(10, 6).also { it.historyLimit = 10 }
        s.feed("a\r\nb\r\nc\r\nd\r\ne")
        s.resize(10, 3)
        assertEquals("e", s.rowText(s.cursorRow))
        assertEquals(2, s.historySize())
        assertEquals("c", s.rowText(0))
    }

 // ---------------------------------------------------------------- BAJA 2: solo http/https
    @Test fun soloEnlacesWeb() {
        assertEquals("https://example.com", UrlSpans.webUrl("https://example.com"))
        assertEquals("http://example.com/x?y=1", UrlSpans.webUrl("http://example.com/x?y=1"))
        assertEquals("https://example.com", UrlSpans.webUrl("example.com"))
        assertEquals("https://example.com:8080/a", UrlSpans.webUrl("example.com:8080/a"))
        for (bad in listOf(
            "intent://scan/#Intent;scheme=zxing;end", "file:///data/data/x", "content://contacts/people",
            "javascript:alert(1)", "data:text/html,hi", "market://details?id=x", "HTTPS://", "http://",
            "https://exa mple.com", "https://a\u0000b",
        )) assertNull(bad, UrlSpans.webUrl(bad))
    }

    @Test fun abrirUrlRechazaOtrosEsquemas() {
        val src = java.io.File("src/main/java/org/nivoshell/penguinshell/system/AndroidController.kt").readText()
        assertTrue(src.contains("UrlSpans.webUrl("))
        assertTrue(src.contains("Solo se pueden abrir enlaces http y https."))
    }

 // ---------------------------------------------------------------- fases B y C: temas
    @Test fun dolarTrasFalloEnRojoSuaveLegibleEnTodosLosTemas() {
        for (t in org.nivoshell.penguinshell.ui.theme.TerminalThemes.all) {
            val c = t.promptFail
            if (t.id == "crimson") {
 // en el tema rojo el rojo ya es el color del texto; el fallo se marca en amarillo.
                assertTrue("${t.id}: amarillo", c.red > 0.9f && c.green > 0.8f && c.blue < 0.6f)
            } else {
                assertTrue("${t.id}: rojo", c.red > 0.9f && c.green < 0.6f && c.blue < 0.65f)
            }
            assertTrue("${t.id}: distinto del texto", c != t.foreground)
            assertTrue("${t.id}: contraste", org.nivoshell.penguinshell.ui.theme.ThemeContrast.ratio(c, t.background) >= 4.5)
        }
 // Carbon ya no usa el casi blanco del error para el $.
        assertTrue(org.nivoshell.penguinshell.ui.theme.TerminalThemes.Minimo.promptFail != org.nivoshell.penguinshell.ui.theme.TerminalThemes.Minimo.error)
        val src = java.io.File("src/main/java/org/nivoshell/penguinshell/ui/terminal/InputLine.kt").readText()
        assertTrue(src.contains("SpanStyle(color = theme.promptFail)"))
    }

    @Test fun temasOledBicoloresConHaloYAnsiVivos() {
        val oled = org.nivoshell.penguinshell.ui.theme.TerminalThemes.all.filter { it.promptGlow }
        assertEquals(9, oled.size) // 7 OLED y dos CRT adicionales
        assertEquals(setOf("p7-crt", "radar-crt"), oled.filter { it.id.endsWith("-crt") }.map { it.id }.toSet())
        for (t in oled) {
            assertTrue(t.promptGlow)
            for (i in 1..15) assertTrue("${t.id} ansi $i", org.nivoshell.penguinshell.ui.theme.ThemeContrast.ratio(t.palette[i], t.background) >= 4.5)
        }
 // Clásicos intactos (sin bicolor ni halo).
        for (id in listOf("carbon", "amber-crt", "green-crt")) {
            val t = org.nivoshell.penguinshell.ui.theme.TerminalThemes.byId(id)
            assertEquals(id, t.id)
            assertFalse(t.promptGlow)
        }
    }

    @Test fun promptDeLasPestanas() {
        val pc = PromptFormat.tabPromptCommand("pixel")
        assertTrue(pc.contains("@pixel"))
 // usuario@equipo en un solo color; carpeta y `$` en el color de texto.
        assertTrue(pc.contains("[1;92m") && !pc.contains("[0;96m") && !pc.contains("[94m"))
        assertTrue(pc.contains("__tl_s=91"))
 // El hostname no puede meter expansiones.
        val evil = PromptFormat.tabPromptCommand("a\$(id)`x`'")
        assertFalse(evil.contains("$(id)"))
        assertFalse(evil.contains("`x`"))
    }
}
