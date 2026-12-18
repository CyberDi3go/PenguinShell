// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.ui.LineKind
import org.nivoshell.penguinshell.ui.TermLine

class WorkOutputModelTest {
    private fun line(text: String, kind: LineKind = LineKind.Output) =
        TermLine(1L, text, kind, prefix = "hidden prompt")

    @Test fun noCommandsSystemMessagesOrBlankQueries() {
        val source = mutableListOf(
            line("cmd", LineKind.Command), line("setup", LineKind.System),
            line("file[5]"), line("  "), line("File[5] missing", LineKind.Error)
        )
        val frozen = WorkOutputSnapshot.capture(source)
        source.clear()
        source.add(line("File[5] added later"))
        val rows = frozen.read()
        assertEquals(listOf(5, 3), rows.map { it.number })
        assertEquals("file[5]", rows.last().text)
        assertTrue(rows.outputMatches(" ", false).isEmpty())
        assertEquals(rows, rows.outputMatches(" FILE[5] ", false))
        assertEquals(listOf(rows.first()), rows.outputMatches("", true))
        assertTrue(rows.outputMatches("setup", true).isEmpty())
        assertTrue(rows.outputMatches(".*", false).isEmpty())
    }

    @Test fun textIsPlainAndSafeToCopyAsOneLine() {
        val row = line("\u001b[31mfailed\u001b[0m\r\n\u0000\u202e\u2028next")
        val clean = WorkOutputSnapshot.capture(listOf(row)).read().single().text
        assertTrue(clean.startsWith("failed") && clean.endsWith("next"))
        assertTrue(clean.none { it.isISOControl() || it == '\u202e' || it == '\u2028' })
    }

    @Test fun captureIsBoundedAndKeepsTheNewestRows() {
        assertTrue(WorkOutputSnapshot.capture(emptyList()).read().isEmpty())
        val source = List(750) { line("output $it") }
        val tail = WorkOutputSnapshot.capture(source).read()
        assertEquals(500, tail.size)
        assertEquals(750, tail.first().number)
        assertEquals(251, tail.last().number)
        val large = List(40) { line("x".repeat(4096)) } + line("y".repeat(4097))
        val bounded = WorkOutputSnapshot.capture(large)
        assertEquals(32, bounded.read().size)
        assertEquals(9, bounded.skipped)
    }

    @Test fun longLinesKeepUnicodeAndMatchingTextVisibleInPreview() {
        val text = "a".repeat(300) + "📌" + "b".repeat(23) + "Échec" + "z".repeat(300)
        val preview = WorkOutputLine(1, text, false).preview("échec")
        assertTrue("Échec" in preview && "📌" in preview)
        assertTrue(preview.startsWith("…") && preview.endsWith("…"))
        assertTrue(preview.length < 160)
    }
}
