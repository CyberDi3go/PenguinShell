/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import io.github.cyberdi3go.penguinshell.core.WordCompletion
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** -d (§24.9): null → la línea queda intacta; TRUNCATED → 199 + «…» sin completar. */
class R7TabAnswerTest {
    private class Line(override var text: String) : TabHost {
        val lists = mutableListOf<List<String>>()
        override val cursor: Int get() = text.length
        override fun setInput(text: String, cursor: Int) { this.text = text }
        override fun showList(rows: List<String>) { lists += rows }
        override val columns = 40
    }

    private fun ctrl(a: TabAnswer) = TabController(object : RichCompletionSource {
        override suspend fun complete(line: String, cursor: Int): List<String> = error("no")
        override suspend fun answer(line: String, cursor: Int) = a
    }, now = { 0L })

    @Test fun unavailableLeavesLineUntouched() {
        val l = Line("cd /us")
        runBlocking { ctrl(TabAnswer.Unavailable).let { it.press(l); it.press(l) } }
        assertEquals("cd /us", l.text); assertTrue(l.lists.isEmpty())
    }

    @Test fun truncatedListsFirst199AndEllipsisWithoutCompleting() {
        val raw = (0 until 199).map { "f%03d".format(it) } + WordCompletion.TRUNCATED
        val w = BashTabSource.words("f", raw, emptyList())
        assertTrue(w.truncated); assertEquals(199, w.words.size)
        val l = Line("ls f")
        runBlocking { ctrl(w).press(l) }
        assertEquals("ls f", l.text)
        assertEquals(1, l.lists.size)
        assertEquals("…", l.lists[0].last())
        val shown = l.lists[0].dropLast(1).joinToString(" ").split(Regex("\\s+")).filter { it.startsWith("f") }
        assertEquals(100, shown.size) // se muestran 100 y «… 99 more»
    }

    @Test fun wordsAreCleanedAndFilteredByLiteral() {
        val w = BashTabSource.words("/us", listOf("/usr/", "/usr/", "x", "/us\u001b[31m"), listOf("/usbx"))
        assertEquals(listOf("/us[31m", "/usbx", "/usr/"), w.words)
    }

    @Test fun uniqueWordCompletesWithEscapes() {
        val l = Line("cd ~/Mis")
        runBlocking { ctrl(TabAnswer.Words(listOf("~/Mis docs/"))).press(l) }
        assertEquals("cd ~/Mis\\ docs/", l.text)
    }
}
