/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AliasNameTest {
    private val builtins = setOf("home", "salir", "exit", "help", "echo")

    @Test fun nombresValidos() {
        assertNull(AliasCommand.rejectName("yt", builtins::contains))
        assertNull(AliasCommand.rejectName("ff_1", builtins::contains))
    }

    @Test fun noTapaHomeSalirExit() {
        for (n in listOf("home", "salir", "exit")) {
            val msg = AliasCommand.rejectName(n, builtins::contains)
            assertNotNull(n, msg)
            assertEquals("alias: '$n' is a built-in command; choose another name", msg)
        }
    }

    @Test fun nombreInvalido() {
        val msg = AliasCommand.rejectName("foo bar", builtins::contains)
        assertEquals("alias: invalid name 'foo bar'", msg)
    }
}
