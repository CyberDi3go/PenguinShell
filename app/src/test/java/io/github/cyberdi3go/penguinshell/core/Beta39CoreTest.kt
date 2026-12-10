package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.LinuxProvider
import io.github.cyberdi3go.penguinshell.api.NoLinuxProvider
import io.github.cyberdi3go.penguinshell.api.ShellSession
import io.github.cyberdi3go.penguinshell.ui.tabs.TabsController
import io.github.cyberdi3go.penguinshell.ui.tabs.annotate
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** reintento de pestaña, reposo sin ruido, enlaces y copia en pestañas. */
class R39CoreTest {
    private class Sess : ShellSession {
        val ch = Channel<String>(Channel.UNLIMITED)
        override val output: Flow<String> = ch.receiveAsFlow()
        override fun write(text: String) {}
        override fun resize(cols: Int, rows: Int) {}
        override val isRunning: StateFlow<Boolean> = MutableStateFlow(true)
        override fun close() { ch.close() }
    }

    private class Prov(var failures: Int) : LinuxProvider by NoLinuxProvider {
        var opened = 0; val touched = mutableListOf<Int>(); val sessions = mutableListOf<Sess>()
        override fun tabUnavailableReason(): String? = null
        override fun openTab(index: Int, cols: Int, rows: Int): ShellSession? {
            opened++
            if (failures > 0) { failures--; return null }
            return Sess().also { sessions += it }
        }
        override fun touchTab(slot: Int) { touched += slot }
    }

    private fun ctl(p: Prov, h: MutableList<HapticPolicy.Kind> = mutableListOf()) =
        TabsController(CoroutineScope(Dispatchers.Unconfined), { p }, { h += it }, Dispatchers.Unconfined, Dispatchers.Unconfined)

    @Test fun siOpenTabFallaSePuedeReintentar() {
        val p = Prov(failures = 1)
        val c = ctl(p)
        c.newTab()
        val t = c.current!!
        c.onSize(t, 40, 10)
        assertEquals(1, p.opened)
        assertNull(t.session)
        assertTrue((0 until t.screen.rows).any { t.screen.rowText(it).contains("retry") })
 // un nuevo tamaño también reintenta (antes se quedaba bloqueada)
        c.retry(t)
        assertEquals(2, p.opened)
        assertNotNull(t.session)
 // con sesión no se reabre
        c.retry(t)
        assertEquals(2, p.opened)
    }

    @Test fun nuevoTamanoTrasUnFalloTambienReintenta() {
        val p = Prov(failures = 1)
        val c = ctl(p)
        c.newTab()
        val t = c.current!!
        c.onSize(t, 40, 10)
        c.onSize(t, 40, 9)
        assertEquals(2, p.opened)
        assertNotNull(t.session)
    }

    @Test fun cambiarAUnaPestanaLaMarcaComoActiva() {
        val p = Prov(0)
        val c = ctl(p)
        c.newTab(); c.newTab()
        c.select(0)
        p.touched.clear()
        c.select(1)
        assertEquals(listOf(2), p.touched)
        c.next()
        assertEquals(listOf(2, 3), p.touched)
    }

    @Test fun cierreDeLaPestanaPorReposoEsSilencioso() {
        val p = Prov(0)
        val h = mutableListOf<HapticPolicy.Kind>()
        val c = ctl(p, h)
        c.newTab()
        val t = c.current!!
        c.onSize(t, 40, 10)
        h.clear()
        p.sessions[0].ch.close()          // FullLinux la cierra por reposo: la salida acaba
        assertEquals(1, c.total)
        assertEquals(0, c.index)
        assertTrue("sin vibración ni texto", h.isEmpty())
        assertTrue(t.screen.rowText(0).isEmpty() || !t.screen.rowText(0).contains("could not"))
    }

 // ---------------------------------------------------------------- enlaces y copia
    @Test fun enlacesTocablesSoloWeb() {
        val theme = TerminalThemes.Minimo
        val row = "see https://example.com/a?b=1 and file:///data/x"
        val chars = row.toCharArray(); val attrs = IntArray(chars.size)
        val a = annotate(chars, attrs, -1, theme, null)
        val links = a.getLinkAnnotations(0, a.length)
        assertEquals(1, links.size)
        assertEquals("https://example.com/a?b=1", (links[0].item as androidx.compose.ui.text.LinkAnnotation.Url).url)
        assertEquals(4, links[0].start)
 // sin URL no hay enlaces
        val plain = "ls -la".toCharArray()
        assertEquals(0, annotate(plain, IntArray(plain.size), -1, theme, null).getLinkAnnotations(0, plain.size).size)
 // el cursor no rompe el texto
        val withCursor = annotate(chars, attrs, 4, theme, null)
        assertEquals(row, withCursor.text)
        assertEquals(1, withCursor.getLinkAnnotations(0, withCursor.length).size)
    }

    @Test fun tabScreenTieneCopiaYEnlaces() {
        val s = java.io.File("src/main/java/io/github/cyberdi3go/penguinshell/ui/tabs/TabScreen.kt").readText()
        assertTrue(s.contains("detectTapGestures"))
        assertTrue(s.contains("onLongPress"))
        assertTrue(s.contains("UrlSpans.webUrl(u)"))
        val t = java.io.File("src/main/java/io/github/cyberdi3go/penguinshell/ui/terminal/TerminalScreen.kt").readText()
        assertTrue(t.contains("settings.gestureLongPress == \"copy\""))
    }
}
