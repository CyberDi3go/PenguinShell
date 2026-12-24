/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalOutputTest {
    private val esc = "\u001b"

    @Test fun coloredOutputAndSplitMarkersSurviveEveryBoundary() {
        val colors = "$esc[34mok$esc[0m".repeat(1_000)
        for (code in listOf("47", "1047", "1049")) {
            val enter = "$esc[?" + code + "h"
            val exit = "$esc[?" + code + "l"
            for (cut in 1 until enter.length) {
                val splitter = AltScreenSplitter()
                assertEquals(
                    listOf(AltScreenSplitter.Part.Normal(colors)),
                    splitter.feed(colors + enter.take(cut)),
                )
                assertEquals(
                    listOf(AltScreenSplitter.Part.Enter, AltScreenSplitter.Part.Alt(colors)),
                    splitter.feed(enter.drop(cut) + colors + exit.take(cut)),
                )
                assertEquals(
                    listOf(AltScreenSplitter.Part.Exit, AltScreenSplitter.Part.Normal("prompt")),
                    splitter.feed(exit.drop(cut) + "prompt"),
                )
                assertFalse(splitter.inAlt)
            }
        }
    }

    @Test fun csiBufferMatchesNumericRulesAndForgetsStaleFields() {
        val parser = CsiParameters()
        for (raw in listOf(
            "1;31;48;5;3", "", "?", "?25;1", ";;+4;38:5;12;-3;0;99999;",
            "2147483647;2147483648;00000000000000000000000000031", ";".repeat(64),
        )) {
            parser.parse(raw, if (raw.startsWith('?')) 1 else 0)
            val expected = raw.removePrefix("?").split(';', ':').map { (it.toIntOrNull() ?: 0).coerceIn(0, 9999) }
            assertEquals(expected, List(parser.size) { parser[it] })
            assertEquals(0, parser[parser.size])
        }
    }

    @Test fun movementCountsAndErasuresRespectMalformedOrLongParameters() {
        val filter = AnsiStripper(markers = true)
        val right = AnsiStripper.CURSOR_RIGHT.toString()
        assertEquals(right.repeat(512), filter.feed("$esc[999999C"))
        assertEquals(right.repeat(3), filter.feed("$esc[000038C"))
        assertEquals(right, filter.feed("$esc[12345;1C"))
        assertEquals("", filter.feed("$esc[00K$esc[02J"))
        assertEquals(AnsiStripper.ERASE_EOL.toString(), filter.feed("$esc[0J"))
    }

    @Test fun editedWrappedRowsCountStoredCharactersAtTheLimit() {
        val lines = SessionLineAssembler(maxLineChars = 14).apply { cols = 10 }
        val filter = AnsiStripper(markers = true)
        fun feed(text: String) = lines.feed(filter.feed(text))

        assertEquals("0123456789abc", feed("0123456789abc").current)
        assertEquals("0123456789ac", feed("\r$esc[C$esc[P").current)
        assertEquals("0123456789a c", feed("$esc[@").current)
        assertEquals("0123456789a", feed("$esc[K").current)
        // Borrar y volver a escribir en la primera fila deja espacios de relleno virtual.
        assertEquals("XY        a", feed("$esc[A\r$esc[2KXY").current)
        assertTrue(feed("$esc[B\r12345678").completed.isEmpty())
        assertEquals(listOf("XY        123456789xyz"), feed("9xyz").completed)
        assertEquals("", lines.current)
        assertEquals("ok", feed("ok").current)
        assertEquals("ok", lines.flush())
    }

    @Test fun progressUpdatesPreserveClearAndTheNewestLines() {
        val prev = LineChunk(listOf("1", "2", "3"), "a", cleared = true)
        val progress = OutputBurst.merge(prev, LineChunk(emptyList(), "b"), 2)
        assertEquals(LineChunk(listOf("2", "3"), "b", true), progress)
        val full = OutputBurst.merge(progress, LineChunk(listOf("4", "5", "6"), "c"), 2)
        assertEquals(LineChunk(listOf("5", "6"), "c", true), full)
        val unlimited = OutputBurst.merge(full, LineChunk(listOf("7"), "d"), 0)
        assertEquals(LineChunk(listOf("5", "6", "7"), "d", true), unlimited)
        val assembled = SessionLineAssembler(maxCompleted = 2).feed("1\n2\n3\n4\n5\n6\n7\n8\n9\n")
        assertEquals(listOf("8", "9"), assembled.completed)
    }

    @Test fun runsIncludeTrailingSpacesAndIsolateTheCursorInAnIndependentSnapshot() {
        val screen = VtScreen(8, 2)
        screen.feed("ab$esc[31mcd$esc[m$esc[1;6H")
        val copy = screen.snapshot()
        screen.reset()
        screen.resize(4, 3)

        fun runs(): List<Triple<String, Int, Boolean>> = buildList {
            copy.forEachRun(0) { text, attr, cursor -> add(Triple(text, VtScreen.fg(attr), cursor)) }
        }

        assertEquals(
            listOf(
                Triple("ab", 0, false), Triple("cd", 2, false), Triple(" ", 0, false),
                Triple(" ", 0, true), Triple("  ", 0, false),
            ),
            runs(),
        )
        copy.feed("$esc[?25l")
        assertEquals(Triple("    ", 0, false), runs().last())
        assertTrue(screen.isBlank())
    }

    @Test fun tabHistoryMatchesEveryCellEvenAfterResizingAndEviction() {
        val screen = VtScreen(8, 3).apply { historyLimit = 3 }
        screen.feed("$esc[31mA$esc[m\r\nB\r\nC\r\nD\r\nE")
        val before = screen.historySnapshot()
        assertEquals(0L, before.firstId)
        assertEquals(listOf("A", "B"), List(before.size) { before.rowText(it) })

        screen.resize(10, 2)
        val resized = screen.historySnapshot()
        assertEquals("C", resized.rowText(2))
        screen.feed("\r\nF\r\nG")
        val after = screen.historySnapshot()
        assertEquals(listOf("C", "D", "E"), List(after.size) { after.rowText(it) })
        assertEquals(resized.firstId + 2, after.firstId)
        for (i in 0 until after.size) {
            val (oldText, oldAttrs) = screen.historyRow(i)!!
            val (text, attrs) = after.copyRow(i)
            assertTrue(oldText.contentEquals(text))
            assertTrue(oldAttrs.contentEquals(attrs))
        }

        // Una vista anterior puede seguir componiéndose tras salir su fila del historial.
        val (text, attrs) = before.copyRow(0)
        text.fill('x')
        attrs.fill(0)
        assertEquals("A", before.rowText(0))
        assertEquals(2, VtScreen.fg(before.copyRow(0).second[0]))
        for (r in 0 until screen.rows) {
            val (chars, styles) = screen.copyRow(r)
            for (c in 0 until screen.cols) {
                assertEquals(screen.charAt(r, c), chars[c])
                assertEquals(screen.attrAt(r, c), styles[c])
            }
            chars.fill('x')
            assertFalse(screen.rowText(r).startsWith('x'))
        }
    }
}
