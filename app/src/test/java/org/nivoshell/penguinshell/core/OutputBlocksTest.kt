package org.nivoshell.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputBlocksTest {
    // $ = orden
    private val screen = listOf("saludo", "\$ls", "a", "b", "\$cd", "\$ping x", "uno", "dos", "\$copiar")
    private val command = { i: Int -> screen[i].startsWith("$") }
    private fun last(n: Int) = OutputBlocks.last(screen.size, n, command) { screen[it].drop(1) }.map { screen[it] }
    private fun around(i: Int) = OutputBlocks.around(screen.size, i, command).map { screen[it] }

    @Test fun laSalidaDeCadaOrden() {
        assertEquals(listOf("uno", "dos"), last(1))
        assertEquals("cd no escribió nada", listOf("a", "b"), last(2))
        assertEquals(listOf("saludo"), last(3))
        assertTrue(last(4).isEmpty())
        assertEquals(listOf("a", "b"), around(1)); assertEquals(listOf("a", "b"), around(3))
        assertEquals(listOf("saludo"), around(0)); assertTrue(around(4).isEmpty()); assertTrue(around(99).isEmpty())
    }

    @Test fun buscaSinDistinguirMayusculas() {
        assertEquals(listOf(0..4, 10..14), OutputBlocks.find("Error: un ERROR", "error"))
        assertTrue(OutputBlocks.find("x", "").isEmpty())
    }

    @Test fun soloSeDiceElTiempoDeLoLargo() {
        assertNull(OutputBlocks.duration(9_900))
        assertEquals("12 s", OutputBlocks.duration(12_400))
        assertEquals("3 min 5 s", OutputBlocks.duration(185_000))
        assertEquals("2 min", OutputBlocks.duration(120_000))
        assertEquals("1 h 2 min", OutputBlocks.duration(3_725_000))
    }
}
