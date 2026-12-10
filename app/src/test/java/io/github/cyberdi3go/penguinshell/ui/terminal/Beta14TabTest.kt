package io.github.cyberdi3go.penguinshell.ui.terminal

import io.github.cyberdi3go.penguinshell.core.WordCompletion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** tope de listas como bash y estado del doble TAB con candidatos de apt. */
class R14TabTest {
    @Test fun listsAbove100AreCappedWithCount() {
        val items = (1..1234).map { "pkg%04d".format(it) }
        val rows = CompletionColumns.layout(items, 80)
        assertEquals("… 1134 more", rows.last())
        assertTrue(rows.dropLast(1).joinToString(" ").split(Regex("\\s+")).size == 100)
        assertEquals(emptyList<String>(), CompletionColumns.layout(emptyList(), 80))
        assertTrue(CompletionColumns.layout((1..100).map { "a$it" }, 80).none { it.contains("more") })
    }

    @Test fun wordsTruncatedMarkerKeepsFirst199() {
        val raw = (1..199).map { "p$it" } + WordCompletion.TRUNCATED
        val w = BashTabSource.words("p", raw, emptyList())
        assertTrue(w.truncated); assertEquals(199, w.words.size)
    }

    private class Host(override var text: String, override var cursor: Int = text.length) : TabHost {
        val shown = ArrayList<List<String>>()
        override fun setInput(text: String, cursor: Int) { this.text = text; this.cursor = cursor }
        override fun showList(rows: List<String>) { shown += rows }
        override val columns = 80
    }

    private class Src(val words: List<String>) : RichCompletionSource {
        override suspend fun complete(line: String, cursor: Int) = words
        override suspend fun answer(line: String, cursor: Int): TabAnswer = TabAnswer.Words(words)
    }

    @Test fun firstTabCompletesCommonPrefixSecondTabListsCandidates() = kotlinx.coroutines.runBlocking {
        var t = 1_000L
        val c = TabController(Src(listOf("python3", "python3-pip", "python3-venv")), { t })
        val h = Host("sudo apt install pyth")
        c.press(h, t)
        assertEquals("sudo apt install python3", h.text)
        assertTrue(h.shown.isEmpty())
        t += 200; c.press(h, t)
        assertEquals(1, h.shown.size)
        assertTrue(h.shown[0].joinToString(" ").let { "python3-pip" in it && "python3-venv" in it })
    }

    @Test fun noCandidatesLeavesTheLineUntouched() = kotlinx.coroutines.runBlocking {
        val c = TabController(Src(emptyList()))
        val h = Host("apt install zzzz")
        c.press(h, 1L); c.press(h, 100L)
        assertEquals("apt install zzzz", h.text); assertTrue(h.shown.isEmpty())
    }
}
