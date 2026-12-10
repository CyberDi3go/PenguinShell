/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class R20EnterGhostTest {
    private val ghost = AppGhost.Ghost(AppMatcher.App("WhatsApp", "com.whatsapp"), "sapp")

    @Test fun usaElGhostYaCalculadoDeLaLineaActual() {
        val a = EnterAppGhost.decide("what", "what", ghost, mayBeApp = true)
        assertEquals(EnterAppGhost.Action.UseCached(ghost), a)
    }

    @Test fun siLaCacheCaducoResuelveFueraDelHiloPrincipal() {
        assertEquals(EnterAppGhost.Action.ResolveOffMain, EnterAppGhost.decide("what", "wh", ghost, true))
        assertEquals(EnterAppGhost.Action.ResolveOffMain, EnterAppGhost.decide("instagram", null, null, true))
        assertTrue(EnterAppGhost.mayBeApp("what") { false })
    }

    @Test fun unaOrdenNoPideLaListaDeApps() {
        assertEquals(EnterAppGhost.Action.Skip, EnterAppGhost.decide("ls", null, null, mayBeApp = false))
        assertFalse(EnterAppGhost.mayBeApp("ls") { it == "ls" })
        assertFalse(EnterAppGhost.mayBeApp("fastfetch") { it == "fastfetch" })
    }
}
