// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.terminal

import android.view.KeyEvent
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nivoshell.penguinshell.ui.LineKind
import org.nivoshell.penguinshell.ui.TermLine

class TerminalInteractionTest {
    @Test fun onlyACleanReleaseOfTheSamePointerCanCountAsATap() {
        assertEquals(PressPhase.HELD, PressPhase.of(true, 1, false, 1f, 8f))
        assertEquals(PressPhase.RELEASED, PressPhase.of(false, 1, false, 8f, 8f))
        assertEquals(PressPhase.CANCELLED, PressPhase.of(false, 1, true, 0f, 8f))
        assertEquals(PressPhase.CANCELLED, PressPhase.of(null, 1, false, 0f, 8f))
        assertEquals(PressPhase.CANCELLED, PressPhase.of(false, 2, false, 0f, 8f))
        assertEquals(PressPhase.CANCELLED, PressPhase.of(false, 1, false, 8.1f, 8f))
        assertEquals(PressPhase.CANCELLED, PressPhase.of(false, 1, false, Float.NaN, 8f))
    }

    @Test fun symbolsReplaceASelectionAndArrowsCollapseItAtTheCorrectEdge() {
        val text = "cd carpeta/dir"
        for (range in listOf(TextRange(3, 10), TextRange(10, 3))) {
            val value = TextFieldValue(text, range, composition = TextRange(3, 10))
            for (key in listOf(ExtraKey.PIPE, ExtraKey.SLASH, ExtraKey.TILDE, ExtraKey.DASH)) {
                val after = PromptEditing.extraKey(value, key)
                assertEquals(TextFieldValue("cd ${key.insert}/dir", TextRange(4)), after)
            }
            val left = TextFieldValue(text, TextRange(3))
            val right = TextFieldValue(text, TextRange(10))
            assertEquals(left, PromptEditing.extraKey(value, ExtraKey.LEFT))
            assertEquals(right, PromptEditing.extraKey(value, ExtraKey.RIGHT))
            assertEquals(left, PromptEditing.control(value, 'b'))
            assertEquals(right, PromptEditing.control(value, 'f'))
            for (letter in "wd") {
                assertEquals(TextFieldValue("cd /dir", TextRange(3)), PromptEditing.control(value, letter))
            }
        }
    }

    @Test fun otherKeyPathsAndCollapsedCursorsStillUseNormalTerminalHandling() {
        val cursor = TextFieldValue("help", TextRange(2))
        for (key in ExtraKey.entries) assertNull(PromptEditing.extraKey(cursor, key))
        for (letter in 'a'..'z') assertNull(PromptEditing.control(cursor, letter))
        val selected = TextFieldValue("help", TextRange(0, 4))
        for (key in listOf(ExtraKey.ESC, ExtraKey.TAB, ExtraKey.CTRL, ExtraKey.UP, ExtraKey.DOWN)) {
            assertNull(PromptEditing.extraKey(selected, key))
        }
        for (letter in "cxvlaer") assertNull(PromptEditing.control(selected, letter))
    }

    @Test fun imeSelectionCannotSplitASurrogatePair() {
        val text = "a🐧b"
        for (range in listOf(TextRange(1, 2), TextRange(2, 1), TextRange(2, 3), TextRange(3, 2))) {
            val value = TextFieldValue(text, range)
            assertEquals(TextFieldValue("a/b", TextRange(2)), PromptEditing.extraKey(value, ExtraKey.SLASH))
            assertEquals(TextFieldValue("ab", TextRange(1)), PromptEditing.control(value, 'd'))
            assertEquals(TextRange(1), PromptEditing.extraKey(value, ExtraKey.LEFT)?.selection)
            assertEquals(TextRange(3), PromptEditing.extraKey(value, ExtraKey.RIGHT)?.selection)
        }
    }

    @Test fun holdingDeleteDoesNotAlsoIssueEof() {
        assertFalse(PromptEditing.suppressRepeat('d', 0, true))
        assertFalse(PromptEditing.suppressRepeat('d', 1, false))
        assertTrue(PromptEditing.suppressRepeat('d', 1, true))
        assertTrue(PromptEditing.suppressRepeat('c', 2, false))
        assertFalse(PromptEditing.suppressRepeat('b', 4, false))
        assertFalse(PromptEditing.suppressRepeat('f', 4, false))
    }

    @Test fun programsOutsideAnAlternateScreenReceiveTheirNavigationKeys() {
        val codes = mapOf(
            KeyEvent.KEYCODE_FORWARD_DEL to "\u001b[3~",
            KeyEvent.KEYCODE_INSERT to "\u001b[2~",
            KeyEvent.KEYCODE_MOVE_HOME to "\u001b[H",
            KeyEvent.KEYCODE_MOVE_END to "\u001b[F",
            KeyEvent.KEYCODE_PAGE_UP to "\u001b[5~",
            KeyEvent.KEYCODE_PAGE_DOWN to "\u001b[6~",
        )
        for ((key, sequence) in codes) assertEquals(sequence, PromptEditing.rawNavigation(key, shift = false))
        assertEquals("\u001b[Z", PromptEditing.rawNavigation(KeyEvent.KEYCODE_TAB, shift = true))
        for (key in listOf(KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DEL)) {
            assertNull(PromptEditing.rawNavigation(key, shift = false))
        }
    }

    @Test fun aFullFinalCellStillHasAVisibleCursor() {
        assertEquals(12f, PromptEditing.cursorWidth(12f, 12f, 60f, 2f), 0f)
        assertEquals(4f, PromptEditing.cursorWidth(56f, 12f, 60f, 2f), 0f)
        for (x in listOf(59.5f, 60f, 60.5f)) {
            assertEquals(2f, PromptEditing.cursorWidth(x, 12f, 60f, 2f), 0f)
        }
        assertEquals(1f, PromptEditing.cursorWidth(1f, 12f, 1f, 2f), 0f)
        assertEquals(0f, PromptEditing.cursorWidth(1f, 12f, 0f, 2f), 0f)
    }

    @Test fun pagingLeavesALineOfContextAndWorksInShortWindows() {
        assertEquals(-180f, OutputMotion.pageStep(200, 20, up = true), 0f)
        assertEquals(180f, OutputMotion.pageStep(200, 20, up = false), 0f)
        assertEquals(10f, OutputMotion.pageStep(10, 20, up = false), 0f)
        assertEquals(-20f, OutputMotion.pageStep(20, 20, up = true), 0f)
        assertEquals(0f, OutputMotion.pageStep(0, 20, up = true), 0f)
    }

    @Test fun fadePolicyTracksInPlaceAppendsAndIgnoresPtyOutput() {
        val lines = mutableListOf<TermLine>()
        fun add(block: Long) {
            lines += TermLine(lines.size.toLong(), "", LineKind.Output, blockId = block)
        }
        assertEquals(0L, OutputMotion.latestFadeBlock(lines, -1))
        add(1)
        assertEquals(0L, OutputMotion.latestFadeBlock(lines, 0))
        repeat(200) { add(2) }
        assertEquals(2L, OutputMotion.latestFadeBlock(lines, 0))
        add(2)
        assertEquals(0L, OutputMotion.latestFadeBlock(lines, 0))
        add(3)
        assertEquals(3L, OutputMotion.latestFadeBlock(lines, 0))
        add(0)
        assertEquals(0L, OutputMotion.latestFadeBlock(lines, 0))
    }

    @Test fun animationsNeverScanTheScrollback() {
        var reads = 0
        val lines = object : AbstractList<TermLine>() {
            override val size = 100_000
            override fun get(index: Int): TermLine {
                reads++
                return TermLine(index.toLong(), "", LineKind.Output, blockId = 4L)
            }
        }
        assertEquals(0L, OutputMotion.latestFadeBlock(lines, -1))
        assertTrue(reads <= 2)
    }
}
