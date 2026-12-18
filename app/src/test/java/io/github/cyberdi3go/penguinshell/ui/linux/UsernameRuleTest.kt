/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** validador puro del campo Username del asistente de alta. */
class UsernameRuleTest {

    @Test fun acceptsValidNames() {
        for (name in listOf("user", "alice", "_x", "a-b1")) {
            assertTrue(name, UsernameRule.isValid(name))
            assertEquals(name, UsernameRule.Result.OK, UsernameRule.validate(name))
            assertNull(name, UsernameRule.message(name))
        }
        assertEquals("user", UsernameRule.DEFAULT)
    }

    @Test fun rejectsInvalidAndReservedNames() {
        val bad = listOf(
            "",
            "Root",
            "root",
            "1abc",
            "a".repeat(33),
            "a b",
            "_apt",
            "systemd-x",
        )
        for (name in bad) {
            assertFalse(name.ifEmpty { "<empty>" }, UsernameRule.isValid(name))
            assertNotNull(name.ifEmpty { "<empty>" }, UsernameRule.message(name))
        }
        assertEquals(UsernameRule.Result.EMPTY, UsernameRule.validate(""))
        assertEquals(UsernameRule.Result.INVALID, UsernameRule.validate("Root"))
        assertEquals(UsernameRule.Result.RESERVED, UsernameRule.validate("root"))
        assertEquals(UsernameRule.Result.INVALID, UsernameRule.validate("1abc"))
        assertEquals(UsernameRule.Result.INVALID, UsernameRule.validate("a".repeat(33)))
        assertEquals(UsernameRule.Result.INVALID, UsernameRule.validate("a b"))
        assertEquals(UsernameRule.Result.RESERVED, UsernameRule.validate("_apt"))
        assertEquals(UsernameRule.Result.RESERVED, UsernameRule.validate("systemd-x"))
    }
}
