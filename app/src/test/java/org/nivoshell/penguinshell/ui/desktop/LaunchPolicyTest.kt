// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.ui.desktop.LaunchPolicy.Action

class LaunchPolicyTest {
    @Test fun defaultsAndMalformedPreferencesAreTerminal() {
        for (v in listOf(null,"","terminal","XFCE","xfce stop","unknown")) assertFalse(LaunchPolicy.enabled(true,v))
        assertFalse(LaunchPolicy.enabled(false,"xfce"))
        assertTrue(LaunchPolicy.enabled(true,"xfce"))
        assertEquals(Action.STAY,LaunchPolicy(false,true).next(true,true,true))
    }
    @Test fun waitsForForegroundAndEngineThenFiresExactlyOnce() {
        val p=LaunchPolicy(true,false)
        assertEquals(Action.WAIT,p.next(false,true,true))
        assertEquals(Action.WAIT,p.next(true,false,true))
        assertEquals(Action.OPEN,p.next(true,true,true))
        repeat(5) { assertEquals(Action.STAY,p.next(true,true,true)) }
    }
    @Test fun neverInterruptsAnotherAction() {
        val p=LaunchPolicy(true,false)
        assertEquals(Action.STAY,p.next(true,true,false))
        assertEquals(Action.STAY,p.next(true,true,true))
    }
    @Test fun explicitChoiceCancelsPendingLaunch() {
        val p=LaunchPolicy(true,false)
        p.cancel()
        assertEquals(Action.STAY,p.next(true,true,true))
    }
    @Test fun incompleteSessionCannotCreateRestartLoop() {
        val p=LaunchPolicy(true,true)
        assertEquals(Action.RECOVER,p.next(true,true,true))
        assertEquals(Action.STAY,p.next(true,true,true))
    }
}
