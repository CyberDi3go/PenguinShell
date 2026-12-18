/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import android.content.Context
import io.github.cyberdi3go.penguinshell.api.EmergencyExit
import io.github.cyberdi3go.penguinshell.core.CommandRegistry
import io.github.cyberdi3go.penguinshell.core.LineParser
import io.github.cyberdi3go.penguinshell.core.OutputLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeCommandTest {
    private class RecordingExit : EmergencyExit {
        var calls = 0
        override fun openHomeChooser(context: Context) {
            calls++
        }
        fun trigger() { calls++ }
    }

    @Test fun registroDeAliasDeEmergencia() {
        val reg = CommandRegistry().apply { register(HomeCommand()) }
        val home = reg.find("home")!!
        for (n in listOf("home", "exit", "android")) {
            assertSame(n, home, reg.find(n))
        }
        org.junit.Assert.assertNull(reg.find("salir"))
    }

    @Test fun parseoLlegaAlComandoHome() {
        val reg = CommandRegistry().apply { register(HomeCommand()) }
        for (n in listOf("home", "exit", "android")) {
            val r = LineParser.parse(
                n,
                isBuiltin = { reg.find(it) != null },
                resolveAlias = { "echo pwned" },
            ) as LineParser.Result.Ok
            assertEquals(n, r.name)
            assertSame(reg.find("home"), reg.find(r.name))
        }
    }

    @Test fun executeInvocaEmergencyExit() {
        val exit = RecordingExit()
        val result = HomeCommand.invokeExit { exit.trigger() }
        assertEquals(1, exit.calls)
        assertEquals(0, result.exitCode)
        assertEquals(HomeCommand.MESSAGE, result.lines.single().text)
        assertEquals(OutputLine.Kind.INFO, result.lines.single().kind)
    }

    @Test fun executeSiFallaNoRevienta() {
        val result = HomeCommand.invokeExit { error("fallo del selector") }
        assertEquals(1, result.exitCode)
        assertTrue(result.lines.single().text.contains("Could not open launcher chooser"))
    }
}
