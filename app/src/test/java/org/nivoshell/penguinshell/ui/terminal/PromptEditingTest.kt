/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptEditingTest {
    @Test fun arrowsAndReadlineMoveByWholeVisibleCharacters() {
        val text = "a🐧e\u0301Z"
        val stops = listOf(0, 1, 3, 5, 6)
        for ((left, right) in stops.zipWithNext()) {
            val a = EditLine(text, left)
            val b = EditLine(text, right)
            assertEquals(KeyAction.Edit(b), ExtraKeys.press(ExtraKey.RIGHT, a))
            assertEquals(KeyAction.Edit(a), ExtraKeys.press(ExtraKey.LEFT, b))
            assertEquals(KeyAction.Edit(b), ExtraKeys.ctrlCombo('f', a))
            assertEquals(KeyAction.Edit(a), ExtraKeys.ctrlCombo('b', b))
        }
    }

    @Test fun arrowStopsAtBothEndsAndEmptyLines() {
        for (text in listOf("", "ls", "🐧", "e\u0301")) {
            val first = EditLine(text, 0)
            val last = EditLine(text, text.length)
            assertEquals(KeyAction.Edit(first), ExtraKeys.press(ExtraKey.LEFT, first))
            assertEquals(KeyAction.Edit(last), ExtraKeys.press(ExtraKey.RIGHT, last))
            assertEquals(KeyAction.None, ExtraKeys.ctrlCombo('D', last))
        }
    }

    @Test fun deleteUnderCursorRemovesEntireEmojiOrAccentedCharacter() {
        for (character in listOf("🐧", "e\u0301", "ñ", "漢")) {
            val line = EditLine("ab" + character + "cd", 2)
            assertEquals(KeyAction.Edit(EditLine("abcd", 2)), ExtraKeys.ctrlCombo('d', line))
        }
    }

    @Test fun imeCannotSplitSurrogatePairDuringAnEdit() {
        val line = EditLine("a🐧b", 2)
        assertEquals(KeyAction.Edit(EditLine("ab", 1)), ExtraKeys.ctrlCombo('d', line))
        assertEquals(KeyAction.Edit(EditLine("a", 1)), ExtraKeys.ctrlCombo('k', line))
        assertEquals(KeyAction.Edit(EditLine("🐧b", 0)), ExtraKeys.ctrlCombo('u', line))
        assertEquals(EditLine("a/🐧b", 2), ExtraKeys.insert(line, "/"))
        assertEquals(KeyAction.Edit(line.copy(cursor = 1)), ExtraKeys.press(ExtraKey.LEFT, line))
        assertEquals(KeyAction.Edit(line.copy(cursor = 3)), ExtraKeys.press(ExtraKey.RIGHT, line))
    }

    @Test fun deleteWordRecognizesSpacesFromOtherKeyboardsWithoutLosingSuffix() {
        for (separator in listOf(" ", "\t", "\u00A0", "\u2003")) {
            val prefix = "cd" + separator
            val deleted = "carpeta🐧" + separator + separator
            val line = EditLine(prefix + deleted + "otra", prefix.length + deleted.length)
            assertEquals(EditLine(prefix + "otra", prefix.length), ExtraKeys.deleteWordBefore(line))
        }
    }

    @Test fun typedCharacterOnlyMatchesExactInsertion() {
        val old = EditLine("a🐧b", 3)
        assertEquals('x', ExtraKeys.typedChar(old, "a🐧xb"))
        assertNull(ExtraKeys.typedChar(old, "a🐧xc"))
        assertNull(ExtraKeys.typedChar(old, "A🐧xb"))
        assertNull(ExtraKeys.typedChar(old, "a🐧🐧b"))
        assertEquals('a', ExtraKeys.typedChar(EditLine("", 0), "a"))
    }

    @Test fun multilineEditPreservesSelectionOffsetsAndBecomesOneLine() {
        val pasted = "echo 🐧\r\ntexto\tfinal\u2028a\u2029b\u0085c\u0000d"
        val result = PromptInput.singleLine(pasted)
        assertEquals("echo 🐧  texto final a b c d", result)
        assertEquals(pasted.length, result.length)
        assertEquals(pasted.indexOf("final"), result.indexOf("final"))
        assertEquals(" ", PromptInput.singleLine("\n"))
    }

    @Test fun normalTypingDoesNotAllocateAnotherString() {
        val unchanged = "cd 'Música/Björk/🐧'".repeat(90)
        assertSame(unchanged, PromptInput.singleLine(unchanged))
    }

    @Test fun reverseSearchMakesRoomOnNarrowScreensAndAfterZoom() {
        assertTrue(PromptInput.compactSearch(430, 10))
        assertFalse(PromptInput.compactSearch(440, 10))
        assertTrue(PromptInput.compactSearch(440, 22))
        assertFalse(PromptInput.compactSearch(1200, 22))
        assertTrue(PromptInput.compactSearch(0, 0))
    }
}
