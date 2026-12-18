// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.full.linux

import org.junit.Assert.*
import org.junit.Test

class ReadlineReplayTest {
    private val start = "\u001b[?2004h"
    private val end = "\u001b[?2004l"
    private val record = start + "false\r\n" + end

    @Test fun queuedReadlineEchoAcrossEveryBoundary() {
        val text = record + "\rfalse\r\n"
        for (cut in 0..text.length) {
            val probe = ReadlineReplay("false")
            assertEquals(end + "\rfalse\r\n", probe.feed(text.take(cut)) + probe.feed(text.drop(cut)))
            assertTrue(probe.done)
            assertEquals("",probe.pending())
        }
    }

    @Test fun keepsARealLineEvenWhenItEqualsTheCommand() {
        for (text in listOf("false\r\n","false","$start$end","$start" + "false\r\nabc", "á\r\n","Contraseña: ")) {
            for (cut in 0..text.length) {
                val probe = ReadlineReplay("false")
                assertEquals(text, probe.feed(text.take(cut)) + probe.feed(text.drop(cut)) + probe.pending())
            }
        }
    }

    @Test fun incompleteSequencesFlushedAtEnd() {
        for (cut in 0 until record.length) {
            val probe = ReadlineReplay("false")
            record.take(cut).forEach { assertEquals("",probe.feed(it.toString())) }
            assertEquals(record.take(cut),probe.pending())
        }
    }

    @Test fun onlyOneFramedEchoCanBeRemoved() {
        val probe = ReadlineReplay("false")
        val kept = (record + record).map { probe.feed(it.toString()) }.joinToString("")
        assertEquals(end + record, kept)
    }
}
