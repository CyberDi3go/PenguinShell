/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalGridTest {
    @Test fun fractionalAdvanceGivesRealColumns() {
        // 8,6 px por carácter en 1080 px: caben 125 columnas; con el redondeo antiguo (9 px) salían 120.
        val adv = TerminalGrid.advance(860)
        assertEquals(125, TerminalGrid.columns(1080, adv))
        assertTrue(TerminalGrid.columns(1080, adv) * adv <= 1080f + 0.01f)
    }

    @Test fun exactFitIsNotLostToFloatError() {
        assertEquals(40, TerminalGrid.columns(400, TerminalGrid.advance(1000)))
    }

    @Test fun neverZero() {
        assertEquals(1, TerminalGrid.columns(0, 8f))
        assertEquals(1, TerminalGrid.columns(5, 8f))
        assertTrue(TerminalGrid.advance(0) > 0f)
    }

    @Test fun rotationChangesColumns() {
        val adv = TerminalGrid.advance(860)
        assertTrue(TerminalGrid.columns(2316, adv) > TerminalGrid.columns(1080, adv))
    }

    @Test fun stoppedPromptHasCwdLikeRunning() {
        val stopped = PromptSource.resolve("ana", "box", linuxOn = false, ptyLine = "").text
        val running = PromptSource.resolve("ana", "box", linuxOn = true, ptyLine = "", bashIdle = true, cwd = "~").text
        assertEquals(running, stopped)
        assertEquals("ana@box:/tmp \$ ".replace("\\", ""), PromptSource.resolve("ana", "box", linuxOn = false, ptyLine = "", cwd = "/tmp").text)
    }

    @Test fun debounceIsAbout100ms() = assertTrue(TerminalGrid.RESIZE_DEBOUNCE_MS in 50L..200L)
}
