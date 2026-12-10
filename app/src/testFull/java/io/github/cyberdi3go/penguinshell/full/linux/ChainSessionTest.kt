package io.github.cyberdi3go.penguinshell.full.linux

import io.github.cyberdi3go.penguinshell.api.ShellSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** tras el alta, la orden pendiente se ejecuta una vez en la sesión normal; si el alta falla, no. */
class ChainSessionTest {
    private class Fake(vararg out: String) : ShellSession {
        val written = mutableListOf<String>()
        override val output: Flow<String> = flowOf(*out)
        override val isRunning: StateFlow<Boolean> = MutableStateFlow(true)
        override fun write(text: String) { written += text }
        override fun resize(cols: Int, rows: Int) {}
        override fun close() {}
    }

    @Test fun relanzaUnaVezTrasAltaCorrecta() = runBlocking {
        val setup = Fake("alta ok\n")
        val shell = Fake("$ ")
        var calls = 0
        val chain = ChainSession(setup) { calls++; shell.also { it.write("apt update\n") } }
        assertEquals(listOf("alta ok\n", "$ "), chain.output.toList())
        assertEquals(1, calls)
        assertEquals(listOf("apt update\n"), shell.written)
        assertFalse(chain.isRunning.value)
    }

    @Test fun altaFallidaNoEjecutaNada() = runBlocking {
        val chain = ChainSession(Fake("fallo\n")) { null }
        assertEquals(listOf("fallo\n"), chain.output.toList())
        assertFalse(chain.isRunning.value)
    }

    @Test fun cerradaAntesNoRelanza() = runBlocking {
        var calls = 0
        val chain = ChainSession(Fake("x")) { calls++; Fake() }
        chain.close()
        chain.output.toList()
        assertEquals(0, calls)
    }
}
