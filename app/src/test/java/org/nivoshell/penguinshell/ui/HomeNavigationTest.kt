// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nivoshell.penguinshell.ui.HomeNavigation.Action
import org.nivoshell.penguinshell.ui.settings.StartMode

class HomeNavigationTest {
    private val home = setOf(Intent.CATEGORY_HOME, Intent.CATEGORY_DEFAULT)

    @Test fun losingFocusNeverRestoresASubmittedCommandOverTheCurrentLine() {
        for ((command, mobile, desktop) in listOf(
            Triple("movil", true, false), Triple("xfce", false, true)
        )) {
            assertFalse(HomeNavigation.acceptsEditorChange("", command, mobile, desktop))
            assertFalse(HomeNavigation.acceptsEditorChange("otro borrador", command, mobile, desktop))
            assertTrue(HomeNavigation.acceptsEditorChange("echo hola", "echo hola", mobile, desktop))
        }
    }

    @Test fun visibleTerminalCanStillTypeReplaceClearAndReenterTheSameCommand() {
        assertTrue(HomeNavigation.acceptsEditorChange("", "movil", false, false))
        assertTrue(HomeNavigation.acceptsEditorChange("movil", "xfce", false, false))
        assertTrue(HomeNavigation.acceptsEditorChange("xfce", "", false, false))
    }

    @Test fun onlyExplicitSystemHomeNavigates() {
        assertTrue(HomeNavigation.isHome(Intent.ACTION_MAIN, home, 0))
        assertTrue(HomeNavigation.isHome(Intent.ACTION_MAIN, setOf(Intent.CATEGORY_HOME),
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT))
        assertFalse(HomeNavigation.isHome(Intent.ACTION_MAIN, home,
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        assertFalse(HomeNavigation.isHome(Intent.ACTION_MAIN, setOf(Intent.CATEGORY_LAUNCHER), 0))
        assertFalse(HomeNavigation.isHome(Intent.ACTION_MAIN, null, 0))
        assertFalse(HomeNavigation.isHome(Intent.ACTION_VIEW, home, 0))
        assertFalse(HomeNavigation.isHome(null, home, 0))
    }

    @Test fun usesTheLatestSelectionOnEveryPressEvenWithAnActiveDesktop() {
        for (active in listOf(false, true)) {
            assertEquals(Action.MOBILE, HomeNavigation.resolve(StartMode.MOBILE, true, active))
            assertEquals(Action.TERMINAL, HomeNavigation.resolve(StartMode.TERMINAL, true, active))
            assertEquals(Action.MOBILE, HomeNavigation.resolve(StartMode.MOBILE, true, active))
        }
    }

    @Test fun repeatedHomeReusesTheOpeningOrBackgroundDesktop() {
        assertEquals(Action.START_XFCE, HomeNavigation.resolve(StartMode.XFCE, true, false))
        repeat(5) {
            assertEquals(Action.SHOW_XFCE, HomeNavigation.resolve(StartMode.XFCE, true, true))
        }
    }

    @Test fun startupAndSafeModeKeepControlUntilTheEngineIsReady() {
        for (mode in StartMode.entries) {
            assertEquals(Action.WAIT, HomeNavigation.resolve(mode, false, false))
            assertEquals(Action.WAIT, HomeNavigation.resolve(mode, false, true))
        }
    }
}
