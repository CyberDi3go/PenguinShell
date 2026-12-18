/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import io.github.cyberdi3go.penguinshell.core.LineRouter.Route
import io.github.cyberdi3go.penguinshell.core.LineRouter.Target
import io.github.cyberdi3go.penguinshell.ui.linux.SessionKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** enrutado con LineRouter, subórdenes de linux en sesión y fila de teclas extra. */
class F2InputTest {
    private val launcher = setOf("help", "clear", "linux", "open")
    private val guest = setOf("apt", "nano", "ls")
    private fun r(line: String) = InputRoute.route(line, { it.lowercase() in launcher }, { it in guest })

    @Test fun usesLineRouterForTargetAndCommand() {
        assertEquals(Route(Target.LAUNCHER, "help"), r("help"))
        assertEquals(Route(Target.LINUX, "apt update"), r("apt update"))
        assertEquals(Route(Target.LINUX, "ls -la"), r("!ls -la"))
        assertEquals(Route(Target.LINUX, "ls /tmp"), r("linux ls /tmp"))
        assertEquals(Route(Target.LAUNCHER, "linux red off"), r("linux red off"))
        assertEquals(Route(Target.UNKNOWN, "unknowncmd"), r("unknowncmd"))
    }

    @Test fun launcherSubcommandsStayInLauncherDuringOpenSession() {
        assertTrue(InputRoute.isLauncherControlInSession("linux red off"))
        assertTrue(InputRoute.isLauncherControlInSession("  linux red on "))
        assertTrue(InputRoute.isLauncherControlInSession("LINUX log"))
        assertTrue(InputRoute.isLauncherControlInSession("linux install"))
        assertFalse(InputRoute.isLauncherControlInSession("linux ls /tmp"))
        assertFalse(InputRoute.isLauncherControlInSession("linux"))
        assertFalse(InputRoute.isLauncherControlInSession("!linux red off"))
        assertFalse(InputRoute.isLauncherControlInSession("apt update"))
    }

    @Test fun extraRowHasRequiredKeysWithDescriptions() {
        assertEquals(
            listOf(ExtraKey.ESC, ExtraKey.TAB, ExtraKey.CTRL, ExtraKey.LEFT, ExtraKey.UP, ExtraKey.RIGHT, ExtraKey.DOWN,
                ExtraKey.PIPE, ExtraKey.SLASH, ExtraKey.TILDE),
            EXTRA_ROW_KEYS,
        )
        EXTRA_ROW_KEYS.forEach { assertTrue(extraKeyDescription(it).isNotBlank()) }
    }

    @Test fun tildeInsertsLocallyAndNeverGoesRaw() {
        val a = ExtraKeys.press(ExtraKey.TILDE, EditLine("cd ", 3))
        assertEquals(KeyAction.Edit(EditLine("cd ~", 4)), a)
        assertNull(SessionKeys.forKey(ExtraKey.TILDE))
        assertEquals("\u001b[D", SessionKeys.forKey(ExtraKey.LEFT))
    }
}
