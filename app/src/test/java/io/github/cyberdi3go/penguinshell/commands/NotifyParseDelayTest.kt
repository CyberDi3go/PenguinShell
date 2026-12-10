/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotifyParseDelayTest {
    @Test fun segundosMinutosHoras() {
        assertEquals(30_000L, NotifyCommand.parseDelay("30s"))
        assertEquals(10 * 60_000L, NotifyCommand.parseDelay("10m"))
        assertEquals(2 * 3_600_000L, NotifyCommand.parseDelay("2h"))
        assertEquals(5 * 60_000L, NotifyCommand.parseDelay("5"))
    }

    @Test fun limites() {
        assertEquals(1000L, NotifyCommand.parseDelay("1s"))
        assertEquals(86_400_000L, NotifyCommand.parseDelay("24h"))
        assertNull(NotifyCommand.parseDelay("0s"))
        assertNull(NotifyCommand.parseDelay("0"))
        assertNull(NotifyCommand.parseDelay("25h"))
        assertNull(NotifyCommand.parseDelay("99999s")) // más de 24 h
    }

    @Test fun invalidos() {
        assertNull(NotifyCommand.parseDelay(null))
        assertNull(NotifyCommand.parseDelay(""))
        assertNull(NotifyCommand.parseDelay("abc"))
        assertNull(NotifyCommand.parseDelay("-5m"))
        assertNull(NotifyCommand.parseDelay("10.5m"))
        assertNull(NotifyCommand.parseDelay("100000s")) // 6 dígitos
    }
}
