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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** al cerrar la última pestaña extra visible se vuelve a la 1 como un cambio normal. */
class R41CoreTest {
    private class Sess : ShellSession {
        val ch = Channel<String>(Channel.UNLIMITED)
        override val output: Flow<String> = ch.receiveAsFlow()
        override fun write(text: String) {}
        override fun resize(cols: Int, rows: Int) {}
        override val isRunning: StateFlow<Boolean> = MutableStateFlow(true)
        override fun close() { ch.close() }
    }

    private class Prov : LinuxProvider by NoLinuxProvider {
        val sessions = mutableListOf<Sess>()
        val watches = mutableListOf<Pair<Boolean, Int?>>()
        override fun tabUnavailableReason(): String? = null
        override fun openTab(index: Int, cols: Int, rows: Int): ShellSession =
            Sess().also { sessions += it }
        override fun setTabWatch(foreground: Boolean, visibleSlot: Int?) { watches += foreground to visibleSlot }
    }

    private fun ctl(p: Prov, h: MutableList<HapticPolicy.Kind> = mutableListOf()) =
        TabsController(CoroutineScope(Dispatchers.Unconfined), { p }, { h += it }, Dispatchers.Unconfined, Dispatchers.Unconfined)

    @Test fun cerrarLaUltimaVisibleVuelveALa1ComoUnCambioNormal() {
        val p = Prov()
        val c = ctl(p)
        c.newTab()
        c.onSize(c.tabs[0], 40, 10)
        assertEquals(1, c.index)
        assertEquals(true to 2, p.watches.last())
        val tick = c.switchTick
        p.watches.clear()
 // exit / reposo en segundo plano: se acaba la sesión de la visible, es la única extra
        p.sessions[0].ch.close()
        assertEquals(1, c.total)
        assertEquals(0, c.index)
        assertNull(c.current)
        assertEquals("switchTick sube (teclado de la 1, si estaba abierto)", tick + 1, c.switchTick)
        assertEquals("visibleSlot pasa a la pestaña 1", true to null, p.watches.last())
    }

    @Test fun laCruzTambienVuelveALa1ComoUnCambioNormal() {
        val p = Prov()
        val c = ctl(p)
        c.newTab(); c.newTab()
        c.onSize(c.tabs[0], 40, 10)
        c.onSize(c.tabs[1], 40, 10)
        c.select(1) // nos quedamos en la 2; luego cerramos la 3 (fondo) y la 2 (visible)
        p.sessions[1].ch.close()
        assertEquals(1, c.index)
 // prompt ocioso para que «×» cierre a la primera (si no, pediría confirmación)
        c.current!!.screen.feed("user@android:~$ ")
        val tick = c.switchTick
        p.watches.clear()
        c.closeButton()
        assertEquals(1, c.total)
        assertEquals(0, c.index)
        assertEquals(tick + 1, c.switchTick)
        assertEquals(true to null, p.watches.last())
        assertNull(TabRules.indicator(c.index, c.total))
    }

    @Test fun cerrarUnaDeFondoDesdeLa1NoCuentaComoCambio() {
        val p = Prov()
        val c = ctl(p)
        c.newTab()
        c.onSize(c.tabs[0], 40, 10)
        c.select(0)
        val tick = c.switchTick
        p.watches.clear()
        p.sessions[0].ch.close()
        assertEquals(0, c.index)
        assertEquals(1, c.total)
        assertEquals("sin salto: seguíamos en la 1", tick, c.switchTick)
        assertTrue(p.watches.isEmpty())
    }
}
