/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.ui.linux.SessionSentinel.CHAR
import io.github.cyberdi3go.penguinshell.ui.linux.SessionSentinel.Field
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Retroceso con la línea local vacía en la sesión Linux → DEL al pty. */
class SessionBackspaceTest {

    @Test fun backspaceIsDel() {
        assertEquals("\u007f", SessionKeys.BACKSPACE)
    }

    @Test fun backspaceGoesToSessionOnlyInLinuxWithEmptyLine() {
        assertTrue(SessionKeys.backspaceGoesToSession(linux = true, localText = ""))
        assertFalse(SessionKeys.backspaceGoesToSession(linux = true, localText = "ls"))
        assertFalse(SessionKeys.backspaceGoesToSession(linux = false, localText = ""))
        assertFalse(SessionKeys.backspaceGoesToSession(linux = false, localText = "ls"))
    }

    @Test fun wrapPutsSentinelFirstAndShiftsCursor() {
        assertEquals(Field("$CHAR", 1, 1), SessionSentinel.wrap(Field("", 0, 0)))
        assertEquals(Field("${CHAR}ls", 3, 3), SessionSentinel.wrap(Field("ls", 2, 2)))
        assertEquals(Field("${CHAR}abc", 1, 4), SessionSentinel.wrap(Field("abc", 0, 3)))
 // La composición del IME también se desplaza.
        assertEquals(Field("${CHAR}ab", 3, 3, 1, 3), SessionSentinel.wrap(Field("ab", 2, 2, 0, 2)))
 // Selección fuera de rango: se recorta.
        assertEquals(Field("${CHAR}ab", 3, 3), SessionSentinel.wrap(Field("ab", 9, 9)))
    }

    @Test fun deletingSentinelOnEmptyLineIsBackspace() {
        val c = SessionSentinel.unwrap(Field("", 0, 0), previousLocal = "")
        assertTrue(c.backspace)
        assertEquals(Field("", 0, 0), c.local)
    }

    @Test fun typingIsNotBackspaceAndSentinelNeverLeaks() {
        val c = SessionSentinel.unwrap(Field("${CHAR}ls", 3, 3), previousLocal = "l")
        assertFalse(c.backspace)
        assertEquals(Field("ls", 2, 2), c.local)
        assertFalse(c.local.text.contains(CHAR))
    }

    @Test fun normalLocalBackspaceStaysLocal() {
 // "ls" → "l": el IME borra la última letra; el centinela sigue.
        val c = SessionSentinel.unwrap(Field("${CHAR}l", 2, 2), previousLocal = "ls")
        assertFalse(c.backspace)
        assertEquals(Field("l", 1, 1), c.local)
    }

    @Test fun deletingSentinelWithTextAtStartIsIgnored() {
 // Cursor al principio de "ls" y Retroceso: no se manda nada (lo local aún no está en el pty).
        val c = SessionSentinel.unwrap(Field("ls", 0, 0), previousLocal = "ls")
        assertFalse(c.backspace)
        assertEquals(Field("ls", 0, 0), c.local)
    }

    @Test fun replacingEverythingIsNotBackspace() {
 // Seleccionar todo (centinela incluido) y escribir.
        val c = SessionSentinel.unwrap(Field("x", 1, 1), previousLocal = "")
        assertFalse(c.backspace)
        assertEquals(Field("x", 1, 1), c.local)
 // Seleccionar todo y borrar con texto: la línea queda vacía, sin DEL.
        val d = SessionSentinel.unwrap(Field("", 0, 0), previousLocal = "abc")
        assertFalse(d.backspace)
        assertEquals("", d.local.text)
    }

    @Test fun cursorBeforeSentinelIsClampedToStart() {
        val c = SessionSentinel.unwrap(Field("${CHAR}ab", 0, 0), previousLocal = "ab")
        assertEquals(Field("ab", 0, 0), c.local)
 // Al volver a envolver, el cursor queda detrás del centinela.
        assertEquals(1, SessionSentinel.wrap(c.local).selStart)
    }

    @Test fun textInsertedBeforeSentinelIsKept() {
        val c = SessionSentinel.unwrap(Field("x${CHAR}ab", 1, 1), previousLocal = "ab")
        assertFalse(c.backspace)
        assertEquals(Field("xab", 1, 1), c.local)
    }

    @Test fun compositionIsShiftedBack() {
        val c = SessionSentinel.unwrap(Field("${CHAR}hol", 4, 4, 1, 4), previousLocal = "ho")
        assertEquals(Field("hol", 3, 3, 0, 3), c.local)
    }

    @Test fun wrapThenUnwrapRoundTrips() {
        for (local in listOf(Field("", 0, 0), Field("echo hi", 4, 4), Field("abc", 1, 2, 0, 3))) {
            val c = SessionSentinel.unwrap(SessionSentinel.wrap(local), previousLocal = local.text)
            assertFalse(c.backspace)
            assertEquals(local, c.local)
        }
    }

    @Test fun offsetMappingHidesSentinel() {
        val field = "${CHAR}ls"
        assertEquals(0, SessionSentinel.visibleOffset(0, field))
        assertEquals(0, SessionSentinel.visibleOffset(1, field))
        assertEquals(2, SessionSentinel.visibleOffset(3, field))
 // Nunca delante del centinela.
        assertEquals(1, SessionSentinel.fieldOffset(0, field))
        assertEquals(3, SessionSentinel.fieldOffset(2, field))
        assertEquals(3, SessionSentinel.fieldOffset(9, field))
 // Sin centinela (modo normal o justo tras borrarlo): identidad.
        assertEquals(2, SessionSentinel.visibleOffset(2, "ls"))
        assertEquals(0, SessionSentinel.fieldOffset(0, ""))
    }
}
