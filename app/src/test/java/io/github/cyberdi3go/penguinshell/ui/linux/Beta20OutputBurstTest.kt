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

class R20OutputBurstTest {
    @Test fun agrupaYCortaAlLimiteDelBuffer() {
        val a = LineChunk(List(3_000) { "a$it" }, "p1")
        val b = LineChunk(List(3_000) { "b$it" }, "p2")
        val m = OutputBurst.merge(a, b, maxCompleted = 5_000)
        assertEquals(5_000, m.completed.size)
        assertEquals("a1000", m.completed.first())
        assertEquals("b2999", m.completed.last())
        assertEquals("p2", m.current)
        val huge = OutputBurst.merge(null, LineChunk(List(200_000) { "y" }, ""), 5_000)
        assertEquals(5_000, huge.completed.size)
        assertEquals("y", huge.completed.last())
    }

    @Test fun elPrimerTrozosePintaYaYLosSiguientesEsperanElThrottle() {
        assertTrue(OutputBurst.shouldFlush(10L, 0L))
        assertFalse(OutputBurst.shouldFlush(20L, 10L, throttleMs = 32L))
        assertTrue(OutputBurst.shouldFlush(42L, 10L, throttleMs = 32L))
        val cleared = OutputBurst.merge(LineChunk(listOf("old"), "x"), LineChunk(listOf("new"), "y", cleared = true), 10)
        assertTrue(cleared.cleared)
        assertEquals(listOf("new"), cleared.completed)
    }
}
