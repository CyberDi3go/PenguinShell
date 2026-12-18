package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.LinuxProvider
import io.github.cyberdi3go.penguinshell.api.NoLinuxProvider
import io.github.cyberdi3go.penguinshell.api.ShellSession
import io.github.cyberdi3go.penguinshell.ui.tabs.TabsController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** al volver a una pestaña se toca; el indicador n/N no salta si se cierra una de fondo. */
class R40CoreTest {
    private class Sess : ShellSession {
        val ch = Channel<String>(Channel.UNLIMITED)
        var closed = false
        override val output: Flow<String> = ch.receiveAsFlow()
        override fun write(text: String) {}
        override fun resize(cols: Int, rows: Int) {}
        override val isRunning: StateFlow<Boolean> = MutableStateFlow(true)
        override fun close() { closed = true; ch.close() }
    }

    private class Prov : LinuxProvider by NoLinuxProvider {
        val sessions = mutableListOf<Sess>()
        val touched = mutableListOf<Int>()
        val watches = mutableListOf<Pair<Boolean, Int?>>()
        override fun tabUnavailableReason(): String? = null
        override fun openTab(index: Int, cols: Int, rows: Int): ShellSession =
            Sess().also { sessions += it }
        override fun touchTab(slot: Int) { touched += slot }
        override fun setTabWatch(foreground: Boolean, visibleSlot: Int?) { watches += foreground to visibleSlot }
    }

    private fun ctl(p: Prov, h: MutableList<HapticPolicy.Kind> = mutableListOf()) =
        TabsController(CoroutineScope(Dispatchers.Unconfined), { p }, { h += it }, Dispatchers.Unconfined, Dispatchers.Unconfined)

    @Test fun cerrarUnaDeFondoActualizaElIndicadorSinSaltarDePestana() {
        val p = Prov()
        val h = mutableListOf<HapticPolicy.Kind>()
        val c = ctl(p, h)
        c.newTab(); c.newTab(); c.newTab()
        c.onSize(c.tabs[0], 40, 10)
        c.onSize(c.tabs[1], 40, 10)
        c.onSize(c.tabs[2], 40, 10)
        c.select(3) // pestaña 4 (la última)
        val shown = c.current!!
        val tick = c.switchTick
        h.clear(); p.touched.clear()
        assertEquals("4/4", TabRules.indicator(c.index, c.total))
 // se cierra la pestaña 2 (fondo): la visible sigue siendo la misma
        p.sessions[0].ch.close()
        assertEquals(3, c.total)
        assertSame(shown, c.current)
        assertEquals("3/3", TabRules.indicator(c.index, c.total))
        assertEquals("sin animación de cambio", tick, c.switchTick)
        assertTrue("sin háptica de cierre", h.isEmpty())
        assertTrue("no se toca ni se rehace el watch", p.touched.isEmpty())
    }

    @Test fun alVolverAPrimerPlanoSeTocaLaVisibleYSeAvisaElRepos() {
        val p = Prov()
        val c = ctl(p)
        c.newTab(); c.newTab()
        c.select(2)
        p.touched.clear(); p.watches.clear()
        c.onForeground(false)
        assertEquals(listOf(false to 3), p.watches)
        assertTrue(p.touched.isEmpty())
        c.onForeground(true)
        assertEquals(listOf(3), p.touched)
        assertEquals(true to 3, p.watches.last())
    }

    @Test fun alCambiarDePestanaSeTocaYSeAvisa() {
        val p = Prov()
        val c = ctl(p)
        c.newTab(); c.newTab()
        p.touched.clear(); p.watches.clear()
        c.select(1)
        assertEquals(listOf(2), p.touched)
        assertEquals(true to 2, p.watches.last())
        c.select(0)
        assertEquals(true to null, p.watches.last())
    }
}
