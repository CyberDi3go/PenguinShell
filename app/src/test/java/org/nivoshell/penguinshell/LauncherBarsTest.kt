// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherBarsTest {
    @Test fun exposedFlagsAreIndependentAndRepeatedInsetsAreIdle() {
        for (status in listOf(false, true)) for (navigation in listOf(false, true)) {
            val bars = LauncherBars(status, navigation, false)
            val state = LauncherBarRecovery()
            assertFalse(state.onInsets(bars, status, navigation, false))
            assertEquals(!status, state.onInsets(bars, true, navigation, false))
            assertEquals(!navigation, state.onInsets(bars, true, true, false))
            repeat(120) { assertFalse(state.onInsets(bars, true, true, false)) }
            assertFalse(state.onInsets(bars, status, navigation, false))
            assertEquals(!status || !navigation, state.onInsets(bars, true, true, false))
        }
    }

    @Test fun backClosingKeyboardRestoresImmersionWithoutFightingIme() {
        val bars = LauncherBars(false, false, false)
        val state = LauncherBarRecovery()
        repeat(30) { assertFalse(state.onInsets(bars, false, true, true)) }
        assertTrue(state.onInsets(bars, false, true, false))
        assertFalse(state.onInsets(bars, false, true, false))
        assertFalse(state.onInsets(bars, false, false, false))
        assertFalse(state.onInsets(bars, false, false, true))
        assertTrue(state.onInsets(bars, false, false, false))
        assertFalse(state.onInsets(bars, false, false, false))
    }

    @Test fun changesWhileKeyboardIsVisibleUseTheNewPreferences() {
        val hidden = LauncherBars(false, false, false)
        val visible = LauncherBars(true, true, false)
        val state = LauncherBarRecovery()
        assertTrue(state.onInsets(hidden, true, true, true))
        assertFalse(state.onInsets(visible, true, true, false))
        assertTrue(state.onInsets(hidden, true, true, false))
        assertFalse(state.onInsets(hidden, true, true, false))
    }

    @Test fun changingScreensRestoresEachBarIndependently() {
        for (hide in listOf(false, true)) for (light in listOf(false, true)) {
            val mobile = LauncherBars.forScreen(false, true, hide, light)
            assertEquals(LauncherBars(false, !hide, false), LauncherBars.forScreen(false, true, hide, light, false))
            assertEquals(mobile, LauncherBars.forScreen(false, true, hide, light, true))
            assertEquals(LauncherBars(true, !hide, false), mobile)
            assertEquals(LauncherBars(false, !hide, light), LauncherBars.forScreen(false, false, hide, light))
            for (startingMobile in listOf(false, true)) {
                assertEquals(LauncherBars(false, false, false), LauncherBars.forScreen(true, startingMobile, hide, light))
            }
        }
    }
}
