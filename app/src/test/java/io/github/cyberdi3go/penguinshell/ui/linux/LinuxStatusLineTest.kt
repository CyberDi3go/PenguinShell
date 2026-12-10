/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.api.LinuxPhase
import io.github.cyberdi3go.penguinshell.api.LinuxShellState
import io.github.cyberdi3go.penguinshell.api.PackageInstall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinuxStatusLineTest {
    @Test fun freeShowsNothing() = assertNull(LinuxStatusLine.text(LinuxShellState(phase = LinuxPhase.FREE)))

    @Test fun startingAndQueued() {
        assertEquals("starting…", LinuxStatusLine.text(LinuxShellState(phase = LinuxPhase.STARTING)))
        assertEquals("starting… (2 queued)", LinuxStatusLine.text(LinuxShellState(phase = LinuxPhase.STARTING, queued = 2)))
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
        assertTrue(LinuxHelpTexts.OFFER_BODY.contains("next time Linux starts"))
        assertFalse(LinuxHelpTexts.OFFER_BODY.contains("password"))
    }
}
