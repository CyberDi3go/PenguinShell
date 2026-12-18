/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** cuándo se cierra la selección pegada. */
class SelectionGuardTest {
    private fun s(n: Int = 1, id: Long = 1, text: String = "", scroll: Boolean = false) = SelectionGuard.Signals(n, id, text, scroll)

    @Test fun dismissesOnOutputTypingAndScroll() {
        val g = SelectionGuard()
        assertFalse(g.shouldDismiss(s(), active = true))
        assertFalse(g.shouldDismiss(s(), active = true)) // nada cambió
        assertTrue(g.shouldDismiss(s(n = 2, id = 2), active = true)) // salida nueva
        assertTrue(g.shouldDismiss(s(n = 2, id = 2, text = "l"), active = true)) // escribir
        assertTrue(g.shouldDismiss(s(n = 2, id = 2, text = "l", scroll = true), active = true)) // scroll
        assertTrue(g.shouldDismiss(s(n = 200, id = 3, text = "l"), active = true)) // recorte con la misma cuenta
    }

    @Test fun nothingToDismissWhenInactive() {
        val g = SelectionGuard()
        assertFalse(g.shouldDismiss(s(), active = false))
        assertFalse(g.shouldDismiss(s(n = 5, scroll = true), active = false))
        assertFalse(g.onTapOutside(active = false))
        assertTrue(g.onTapOutside(active = true))
    }
}
