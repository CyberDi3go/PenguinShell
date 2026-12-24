/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimerParseDelayTest {
    @Test fun segundosMinutosHoras() {
        assertEquals(30_000L, TimerCommand.parseDelay("30s"))
        assertEquals(10 * 60_000L, TimerCommand.parseDelay("10m"))
        assertEquals(2 * 3_600_000L, TimerCommand.parseDelay("2h"))
        assertEquals(5 * 60_000L, TimerCommand.parseDelay("5"))
    }

    @Test fun limites() {
        assertEquals(1000L, TimerCommand.parseDelay("1s"))
        assertEquals(86_400_000L, TimerCommand.parseDelay("24h"))
        assertNull(TimerCommand.parseDelay("0s"))
        assertNull(TimerCommand.parseDelay("0"))
        assertNull(TimerCommand.parseDelay("25h"))
        assertNull(TimerCommand.parseDelay("99999s")) // más de 24 h
    }

    @Test fun invalidos() {
        assertNull(TimerCommand.parseDelay(null))
        assertNull(TimerCommand.parseDelay(""))
        assertNull(TimerCommand.parseDelay("abc"))
        assertNull(TimerCommand.parseDelay("-5m"))
        assertNull(TimerCommand.parseDelay("10.5m"))
        assertNull(TimerCommand.parseDelay("100000s")) // 6 dígitos
    }
}
