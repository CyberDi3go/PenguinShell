/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nivoshell.penguinshell.core.CommandsBootstrap
import org.nivoshell.penguinshell.core.LineRouter
import org.nivoshell.penguinshell.system.TimerAlert
import java.io.File

/** «notify» ya no existe y «timer» sirve aunque la edición no pueda notificar. */
class TimerWithoutNotifyTest {

    @Test fun notifyDesapareceYTimerSeConserva() {
        val registry = CommandsBootstrap.buildRegistry()
        assertNull(registry.find("notify"))
        assertNull(registry.find("remind"))
        assertNotNull(registry.find("timer"))
        assertNotNull(registry.find("notif"))
        assertFalse("notify" in LineRouter.LAUNCHER_STAY)
        assertFalse(registry.all().any { Regex("\\bnotify\\b").containsMatchIn(it.manual) })
        for (guide in listOf("Guia.md", "Guide.md")) {
            assertFalse(guide, File("../docs/$guide").readText().contains("`notify`"))
        }
    }

    @Test fun sinPermisoDeclaradoNoSePideNada() {
        assertEquals(TimerAlert.NONE, TimerAlert.of(sdk = 33, declared = false, granted = false, canPost = false))
        assertEquals(TimerAlert.NONE, TimerAlert.of(sdk = 36, declared = false, granted = false, canPost = false))
    }

    @Test fun dondeSePuedeSigueAvisando() {
        assertEquals(TimerAlert.ASK, TimerAlert.of(sdk = 33, declared = true, granted = false, canPost = false))
        assertEquals(TimerAlert.NOTIFY, TimerAlert.of(sdk = 33, declared = true, granted = true, canPost = true))
        assertEquals(TimerAlert.NOTIFY, TimerAlert.of(sdk = 32, declared = false, granted = false, canPost = true))
        assertEquals(TimerAlert.NONE, TimerAlert.of(sdk = 32, declared = false, granted = false, canPost = false))
    }

    @Test fun laConfirmacionDiceSiHabraAviso() {
        assertEquals("Cuenta atrás: 10m (tea).", TimerCommand.confirmation("10m", "tea", notified = true))
        assertTrue(TimerCommand.confirmation("10m", "", notified = false).endsWith("escribe 'timer' para mirarla."))
    }
}
