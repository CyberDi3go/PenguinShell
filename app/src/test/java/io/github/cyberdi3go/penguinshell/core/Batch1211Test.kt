package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import io.github.cyberdi3go.penguinshell.commands.TagCommand
import io.github.cyberdi3go.penguinshell.data.ConfigDiff
import io.github.cyberdi3go.penguinshell.data.ConfigParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch1211Test {
    private fun ok(t: String) = (ConfigParser.parse(t) as ConfigParser.Result.Ok).parsed
    private fun fails(t: String) = ConfigParser.parse(t) is ConfigParser.Result.Fail

    @Test fun parseTags() {
        val p = ok("tag.Games = com.a.b, com.c.d, com.a.b\ntag.empty =\n")
        assertEquals(listOf("com.a.b", "com.c.d"), p.tags["games"])
        assertEquals(emptyList<String>(), p.tags["empty"])
        assertTrue(fails("tag.bad name = a.b"))
        assertTrue(fails("tag.g = notapkg"))
        assertTrue(fails("tag.g = a.b\ntag.g = c.d"))
    }

    @Test fun renderRoundTrip() {
        val tags = mapOf("work" to listOf("x.y"), "games" to listOf("a.b", "c.d"))
        val text = ConfigParser.render(TerminalSettings(), emptyMap(), tags)
        assertTrue(text.indexOf("tag.games") < text.indexOf("tag.work"))
        assertEquals(tags, ok(text).tags)
    }

    @Test fun diffTags() {
        val p = ok("tag.games = a.b\ntag.work = x.y\n")
        val plan = ConfigDiff.plan(TerminalSettings(), emptyMap(), p, mapOf("games" to listOf("a.b")))
        assertEquals(mapOf("work" to listOf("x.y")), plan.tags)
        assertEquals(1, plan.lines.size)
        assertTrue(plan.lines[0].startsWith("tag work: (new)"))
    }

    @Test fun guard() {
        assertTrue(HistoryGuard.runsConfigApply("config apply"))
        assertTrue(HistoryGuard.runsConfigApply("CONFIG Apply | cat"))
        assertTrue(HistoryGuard.runsConfigApply("ca") { if (it == "ca") "config apply" else null })
        assertTrue(HistoryGuard.runsConfigApply("loop") { "loop" })
        assertFalse(HistoryGuard.runsConfigApply("config show"))
        assertFalse(HistoryGuard.runsConfigApply("echo apply config"))
    }

    @Test fun uninstalledNotCounted() {
        assertEquals(1, TagCommand.countInstalled(listOf("a.b", "gone.app"), setOf("a.b")))
        assertEquals(2, TagCommand.countInstalled(listOf("a.b", "gone.app"), emptySet()))
    }
}

class AliasPipeTest {
    private val al = mapOf("ag" to "apps | grep", "top3" to "apps \$1 | head 3", "a" to "apps")
    private fun e(l: String) = AliasPipe.expand(l, { it == "apps" || it == "grep" }, { al[it] })

    @org.junit.Test fun cases() {
        org.junit.Assert.assertEquals("apps | grep steam", e("ag steam"))
        org.junit.Assert.assertEquals("apps 'my app' | head 3 | wc -l", e("top3 'my app' | wc -l"))
        org.junit.Assert.assertNull(e("a steam"))
        org.junit.Assert.assertNull(e("apps | grep x"))
        org.junit.Assert.assertNull(e("nothing"))
    }
}

class Batch1212Test {
    @org.junit.Test fun aliasBombFails() {
        val body = (1..900).joinToString(" ") { "\$@" }
        val args = (1..900).map { "x" }.joinToString(" ")
        val r = LineParser.parse("b $args", { it == "echo" }, { if (it == "b") "echo $body" else null })
        org.junit.Assert.assertTrue(r is LineParser.Result.Fail)
    }

    @org.junit.Test fun aliasNormalStillWorks() {
        val r = LineParser.parse("g hi there", { it == "echo" }, { if (it == "g") "echo \$2 \$1" else null })
        org.junit.Assert.assertEquals(LineParser.Result.Ok("echo", listOf("there", "hi")), r)
    }

    @org.junit.Test fun aliasPipeChainAndLoop() {
        val al = mapOf("a1" to "a2 | head 3", "a2" to "apps | grep x", "l1" to "l2 | head 1", "l2" to "l1 | head 1")
        org.junit.Assert.assertEquals("apps | grep x | head 3", AliasPipe.expand("a1", { it == "apps" }, { al[it] }))
        val loop = AliasPipe.expand("l1", { false }, { al[it] })
        org.junit.Assert.assertTrue(loop == null || loop.length <= LineParser.MAX_LINE)
    }

    @org.junit.Test fun pipeInputCapped() {
        val big = CommandResult((1..60_000).map { OutputLine("l$it") })
        val r = Pipeline.apply(big, listOf(Pipeline.Filter.Wc('l')))
        org.junit.Assert.assertEquals("${Pipeline.MAX_INPUT_LINES}", r.lines.single().text)
    }
}
