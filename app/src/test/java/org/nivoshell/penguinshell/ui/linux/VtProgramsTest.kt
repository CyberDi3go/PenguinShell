// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What btop, htop, vim, neovim, fzf and ncurses really send for TERM=xterm-256color. */
class VtProgramsTest {
    private val e = "\u001B"
    private fun screen(cols: Int = 20, rows: Int = 3, text: String) = VtScreen(cols, rows).apply { feed(text) }

    @Test fun ncursesRepeatsACharacterInsteadOfSendingIt() {
        // terminfo: rep=%p1%c\E[%p2%{1}%-%db
        val s = screen(text = "$e[7m $e[19b$e[m\r\n-$e[4bx")
        for (x in 0 until 20) assertTrue("$x", VtScreen.inverse(s.attrAt(0, x)))
        assertEquals("-----x", s.rowText(1))
    }

    @Test fun indexedAndTrueColorsKeepAColor() {
        val s = screen(text = "$e[38;5;208ma$e[48;5;236mb$e[0;38;2;255;135;0mc$e[48;2;30;30;30md$e[0me")
        assertEquals(209, VtScreen.fg(s.attrAt(0, 0)))
        assertEquals(237, VtScreen.bg(s.attrAt(0, 1)))
        assertEquals(209, VtScreen.fg(s.attrAt(0, 2)))
        assertEquals(234 + 1, VtScreen.bg(s.attrAt(0, 3)))
        assertEquals(0, s.attrAt(0, 4))
        for (index in 16..255) {
            val gray = index >= 232
            val v = index - 16
            fun level(x: Int) = if (x == 0) 0 else 55 + x * 40
            val rgb = if (gray) List(3) { 8 + (index - 232) * 10 } else listOf(level(v / 36), level(v / 6 % 6), level(v % 6))
            assertEquals(index, VtScreen.nearest(rgb[0], rgb[1], rgb[2]))
        }
    }

    @Test fun colonsBelongToTheCodeBeforeThem() {
        val s = screen(text = "$e[31;4:3ma$e[38:2::0:0:255mb$e[38:5:208mc$e[4:0md")
        assertEquals(2, VtScreen.fg(s.attrAt(0, 0)))
        assertTrue(s.attrAt(0, 0) and VtScreen.UNDERLINE != 0)
        assertFalse(s.attrAt(0, 0) and VtScreen.ITALIC != 0)
        assertEquals(22, VtScreen.fg(s.attrAt(0, 1)))
        assertEquals(209, VtScreen.fg(s.attrAt(0, 2)))
        assertFalse(s.attrAt(0, 3) and VtScreen.UNDERLINE != 0)
    }

    @Test fun keyboardRequestsNeitherMoveTheCursorNorResetColors() {
        val s = screen(text = "$e[2;5H$e[1;32m$e[>4;2m$e[>1u$e[=5;1u$e[<u$e[!p$e[2 qx")
        assertEquals("    x", s.rowText(1))
        assertEquals(3, VtScreen.fg(s.attrAt(1, 4)))
        assertTrue(VtScreen.bold(s.attrAt(1, 4)))
    }

    @Test fun wrapCanBeTurnedOff() {
        val s = screen(5, 2, "$e[?7labcdefgh")
        assertEquals("abcdh", s.rowText(0))
        assertEquals("", s.rowText(1))
        s.feed("$e[?7h\r12345678")
        assertEquals("678", s.rowText(1))
    }

    @Test fun lineDrawingCharset() {
        assertEquals(31, VtScreen.LINES.length)
        val s = screen(text = "$e(0lqqk$e(Blqk\r\n$e)0a\u000Ex\u000Fx$e#8$e%G")
        assertEquals("┌──┐lqk", s.rowText(0))
        assertEquals("a│x", s.rowText(1))
    }

    @Test fun marksDoNotTakeACell() {
        val s = screen(5, 2, "cafe\u0301!\u2764\uFE0F")
        assertEquals("café!", s.rowText(0))
        assertEquals("\u2764", s.rowText(1))
    }

    @Test fun tabsGoBothWays() {
        val s = screen(text = "$e[1;18H$e[Za$e[2Zb$e[Ic")
        assertEquals("        b       c", s.rowText(0))
    }

    /** Whatever arrives, cut anywhere, the grid stays usable. */
    @Test fun noInputBreaksTheGrid() {
        val random = java.util.Random(7)
        val pieces = listOf("$e[", "$e]", e, "?", ";", ":", ">", "0", "7", "99999", "1049", "h", "l", "m", "r", "b", "L", "M", "P", "@",
            "S", "T", "J", "K", "H", "A", "B", "Z", "I", "\n", "\r", "\t", "\b", "$e(0", "$e(B", "x", "é", "\u0301", "\uD83D\uDE00", "$e" + "7", "$e" + "8", "$e" + "M", "\u000E")
        repeat(300) {
            val s = VtScreen(2 + random.nextInt(30), 2 + random.nextInt(10)).apply { historyLimit = random.nextInt(3) * 5 }
            repeat(150) {
                s.feed(pieces[random.nextInt(pieces.size)])
                if (random.nextInt(20) == 0) s.resize(2 + random.nextInt(30), 2 + random.nextInt(10))
                assertTrue(s.cursorRow in 0 until s.rows && s.cursorCol in 0 until s.cols)
            }
            s.snapshot(); s.mapRows { r -> s.rowText(r) }
        }
    }
}
