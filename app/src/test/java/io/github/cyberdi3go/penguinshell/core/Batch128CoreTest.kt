/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.core.AppMatcher.App
import io.github.cyberdi3go.penguinshell.core.AppMatcher.Match
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch128CoreTest {
    private fun res(vararg l: String) = CommandResult(l.map { OutputLine(it) })
    private fun run(r: CommandResult, vararg stages: String): List<String> =
        Pipeline.apply(r, stages.map { (Pipeline.parseFilter(it) as Pipeline.Parsed.Ok).filter }).lines.map { it.text }

    @Test fun revConEmojis() {
        assertEquals(listOf("olleh", "🎮a"), run(res("hello", "a🎮"), "rev"))
        assertEquals("👍🏽 é", Pipeline.reverseText("é 👍🏽"))
        assertTrue(Pipeline.parseFilter("rev x") is Pipeline.Parsed.Fail)
    }

    @Test fun tr() {
        assertEquals(listOf("HELLO 1"), run(res("hello 1"), "tr a-z A-Z"))
        assertEquals(listOf("hll"), run(res("hello"), "tr -d aeiou"))
        assertEquals(listOf("x-yxx"), run(res("a-baa"), "tr ab xy"))
        assertEquals(listOf("🙂b"), run(res("ab"), "tr a 🙂"))
        assertEquals(listOf("xxxd"), run(res("abcd"), "tr abc x"))
        for (bad in listOf("tr", "tr a", "tr -d", "tr z-a b", "tr a b c")) {
            assertTrue(bad, Pipeline.parseFilter(bad) is Pipeline.Parsed.Fail)
        }
    }

    @Test fun pipeLarga() {
        val r = res(*Array(50) { "line $it" })
        assertEquals(listOf("3"), run(r, "grep 1", "sort -r", "head 5", "tail 3", "tr a-z A-Z", "rev", "uniq", "wc -l"))
        assertEquals(Pipeline.MAX_STAGES, 8)
    }

    @Test fun emojisEnNombresDeApps() {
        val game = App("🎮 Games", "a.games")
        val star = App("Star ⭐ Walk", "a.star")
        val cam = App("Cámara", "a.cam")
        val all = listOf(game, star, cam)
        assertEquals(Match.One(game), AppMatcher.resolve("gam", all))
        assertEquals(Match.One(game), AppMatcher.resolve("🎮", all))
        assertEquals(Match.One(star), AppMatcher.resolve("walk", all))
        assertEquals(Match.One(cam), AppMatcher.resolve("camara", all))
        assertTrue(AppMatcher.isSubsequence("stw", "star⭐walk"))
        assertEquals(5, AppMatcher.score("st wk", star))
        assertFalse(AppMatcher.resolve("st wk", all) is Match.One)
    }

    @Test fun wrapNoParteEmojis() {
        val s = "🎮".repeat(10)
        for (cols in 1..7) {
            for (l in TextLayout.wrap(s, cols)) {
                assertFalse("cols=$cols «$l»", l.isNotEmpty() && Character.isHighSurrogate(l.last()))
                assertFalse("cols=$cols «$l»", l.isNotEmpty() && Character.isLowSurrogate(l.first()))
            }
            assertEquals(s, TextLayout.wrap(s, cols).joinToString(""))
        }
    }
}
