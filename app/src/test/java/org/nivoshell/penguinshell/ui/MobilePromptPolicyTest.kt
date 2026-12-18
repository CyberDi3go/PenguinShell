// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nivoshell.penguinshell.api.LinuxPhase
import org.nivoshell.penguinshell.api.LinuxShellState
import org.nivoshell.penguinshell.api.PackageInstall
import org.nivoshell.penguinshell.api.PasswdFlow

class MobilePromptPolicyTest {
    private val ready = LinuxShellState(phase = LinuxPhase.FREE, lastExitCode = 0)

    private fun allowed(
        st: LinuxShellState = ready, connected: Boolean = true,
        passwd: PasswdFlow = PasswdFlow.Idle, secret: Boolean = false,
        fullScreen: Boolean = false, confirming: Boolean = false
    ) = MobilePromptPolicy.permits(st, connected, passwd, secret, fullScreen, confirming)

    @Test fun ordinaryPromptAfterCommandAndAfterStopping() {
        assertTrue(allowed())
        assertTrue(allowed(ready.copy(lastExitCode = 1)))
        for (phase in listOf(LinuxPhase.NOT_INSTALLED, LinuxPhase.UNAVAILABLE, LinuxPhase.STOPPED)) {
            assertTrue(allowed(ready.copy(phase = phase), connected = false))
            assertFalse(allowed(ready.copy(phase = phase)))
        }
    }

    @Test fun neverRouteRootProgramsOrUntrustedTransitions() {
        assertFalse(allowed(connected = false))
        for (phase in listOf(LinuxPhase.STARTING, LinuxPhase.BUSY, LinuxPhase.STOPPING)) {
            assertFalse(allowed(ready.copy(phase = phase)))
            assertFalse(allowed(ready.copy(phase = phase), connected = false))
        }
        assertFalse(allowed(ready.copy(root = true)))
        assertFalse(allowed(ready.copy(queued = 1)))
        assertFalse(allowed(ready.copy(packageInstall = PackageInstall.Running)))
        assertFalse(allowed(fullScreen = true))
        assertFalse(allowed(confirming = true))
    }

    @Test fun credentialsAlwaysTakePrecedence() {
        assertFalse(allowed(secret = true))
        for (stage in listOf(PasswdFlow.ConfirmDeviceLock, PasswdFlow.AskNewPassword, PasswdFlow.Running)) {
            assertFalse(allowed(passwd = stage))
            assertFalse(allowed(ready.copy(phase = LinuxPhase.STOPPED), connected = false, passwd = stage))
        }
        assertTrue(allowed(passwd = PasswdFlow.Done))
        assertTrue(allowed(passwd = PasswdFlow.Failed("cancelled")))
    }
}
