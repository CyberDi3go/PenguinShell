// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.terminal

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CompletionInteractionTest {
    private class Field(override var text: String = "ap") : TabHost {
        override var cursor = text.length
        override val columns = 60
        val listings = mutableListOf<List<String>>()
        override fun setInput(text: String, cursor: Int) {
            this.text = text
            this.cursor = cursor
        }
        override fun showList(rows: List<String>) { listings += rows }
    }

    private class AsyncCompletion : CompletionSource {
        val host = Field()
        var queries = 0
        var inProgram = false
        var inFullScreen = false
        var linux = true
        var beforeAnswer: () -> Unit = {}
        var answer = listOf("apt-cache", "apt-get")
        private var timeMs = 0L
        val tab = TabKeyDispatcher(
            launch = { task -> runBlocking { task() } },
            source = { this },
            linuxOn = { linux },
            fullScreen = { inFullScreen },
            foregroundProgram = { inProgram },
            sendTab = { error("unexpected PTY input") },
            legacy = { error("unexpected fallback") },
            host = host,
            now = { timeMs += 100; timeMs },
        )

        override suspend fun complete(line: String, cursor: Int): List<String> {
            queries++
            if (queries == 1) beforeAnswer()
            return answer
        }
    }

    @Test fun changingContextDuringTheLookupDiscardsAnAnswerAndAnyQueuedTab() {
        for (transition in 0..2) {
            val source = AsyncCompletion()
            source.beforeAnswer = {
                source.tab.onTab()
                when (transition) {
                    0 -> source.inProgram = true
                    1 -> source.inFullScreen = true
                    else -> source.linux = false
                }
            }
            source.tab.onTab()
            assertEquals(1, source.queries)
            assertEquals("ap", source.host.text)
            assertTrue(source.host.listings.isEmpty())
        }
    }

    @Test fun aSecondTabWaitsForTheFirstCompletionAndListsItsOptions() {
        val source = AsyncCompletion()
        source.beforeAnswer = { source.tab.onTab() }
        source.tab.onTab()
        assertEquals(2, source.queries)
        assertEquals("apt-", source.host.text)
        assertEquals(1, source.host.listings.size)
    }

    @Test fun queuedTabDoesNotChangeANewerDraft() {
        val source = AsyncCompletion()
        source.beforeAnswer = {
            source.tab.onTab()
            source.host.setInput("otra", 4)
        }
        source.tab.onTab()
        assertEquals(1, source.queries)
        assertEquals("otra", source.host.text)
        assertTrue(source.host.listings.isEmpty())
    }

    @Test fun movingTheCursorStartsANewTabSequence() {
        val tabs = DoubleTab()
        assertFalse(tabs.press(100, "up up", 2))
        assertFalse(tabs.press(150, "up up", 5))
        assertTrue(tabs.press(200, "up up", 5))
        assertFalse(tabs.press(300, "up up", 2))
        tabs.updateText("update up", 6)
        assertTrue(tabs.press(350, "update up", 6))
    }

    @Test fun cancellationReachesTheCallerAndTheDispatcherCanBeUsedAgain() {
        val source = AsyncCompletion()
        source.beforeAnswer = { throw CancellationException("editor closed") }
        try {
            source.tab.onTab()
            fail("the cancelled lookup was not propagated")
        } catch (_: CancellationException) {
            assertEquals("ap", source.host.text)
        }
        source.tab.onTab()
        assertEquals("apt-", source.host.text)
        assertTrue(source.host.listings.isEmpty())
    }

    @Test fun promptAndCompletionTruncationKeepUnicodePairsIntact() {
        assertEquals("", PromptText.sanitize("abc", 0))
        assertEquals("abc", PromptText.sanitize("abc🐧def", 4))
        assertEquals("abc🐧", PromptText.sanitize("abc🐧def", 5))
        assertEquals("…abc", PromptText.shortenCwd("home🐧abc", 6))
        val label = "12345678🐧abc"
        assertEquals(listOf("12345678…"), CompletionColumns.layout(listOf(label), 10))
        assertEquals(TabResult.None, TabCompleter.apply("a🐧b", 2, listOf("abc")))
    }
}
