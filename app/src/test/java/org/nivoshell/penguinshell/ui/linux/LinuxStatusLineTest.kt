/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

import org.nivoshell.penguinshell.api.LinuxPhase
import org.nivoshell.penguinshell.api.LinuxShellState
import org.nivoshell.penguinshell.api.PackageInstall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinuxStatusLineTest {
    @Test fun freeShowsNothing() = assertNull(LinuxStatusLine.text(LinuxShellState(phase = LinuxPhase.FREE)))

    @Test fun startingAndQueued() {
        assertEquals("arrancando…", LinuxStatusLine.text(LinuxShellState(phase = LinuxPhase.STARTING)))
        assertEquals("arrancando… (2 en cola)", LinuxStatusLine.text(LinuxShellState(phase = LinuxPhase.STARTING, queued = 2)))
    }

    @Test fun installStates() {
        assertEquals(LinuxStatusLine.INSTALLING, LinuxStatusLine.text(LinuxShellState(phase = LinuxPhase.STARTING, packageInstall = PackageInstall.Running)))
        assertEquals(LinuxStatusLine.INSTALL_WAITING, LinuxStatusLine.text(LinuxShellState(phase = LinuxPhase.FREE, packageInstall = PackageInstall.Queued)))
        assertNull(LinuxStatusLine.text(LinuxShellState(phase = LinuxPhase.FREE, packageInstall = PackageInstall.Done)))
    }

    @Test fun failureIsClearAndSanitized() {
        val t = LinuxStatusLine.text(LinuxShellState(phase = LinuxPhase.FREE, packageInstall = PackageInstall.Failed("apt exit 100\u001B[31m\nX")))!!
        assertTrue(t.startsWith(LinuxStatusLine.FAILED_PREFIX) && t.endsWith(LinuxStatusLine.FAILED_SUFFIX))
        assertFalse(t.contains('\u001B') || t.contains('\n'))
    }

    @Test fun offerSaysNextStart() {
        assertTrue(LinuxHelpTexts.OFFER_BODY.contains("próxima vez que arranque Linux"))
        assertFalse(LinuxHelpTexts.OFFER_BODY.contains("contraseña"))
    }
}
