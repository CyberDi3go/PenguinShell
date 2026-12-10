package io.github.cyberdi3go.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PipelineTest {
    private fun res(vararg l: String) = CommandResult(l.map { OutputLine(it) })
    private fun run(r: CommandResult, vararg stages: String): List<String> =
        Pipeline.apply(r, stages.map { (Pipeline.parseFilter(it) as Pipeline.Parsed.Ok).filter }).lines.map { it.text }

    @Test fun splitRespectsQuotesAndEscapes() {
        assertEquals(listOf("apps", "grep a"), Pipeline.split("apps | grep a"))
        assertEquals(listOf("echo \"a|b\""), Pipeline.split("echo \"a|b\""))
        assertEquals(listOf("echo a\\|b"), Pipeline.split("echo a\\|b"))
        assertEquals(listOf("", "grep x"), Pipeline.split("| grep x"))
    }

    @Test fun grepFlags() {
        val r = res("Chrome", "chess", "Maps")
        assertEquals(listOf("chess"), run(r, "grep ch"))
        assertEquals(listOf("Chrome", "chess"), run(r, "grep -i CH"))
        assertEquals(listOf("Maps"), run(r, "grep -iv ch"))
        assertEquals(listOf("2"), run(r, "grep -ic ch"))
        assertEquals(listOf("Maps"), run(r, "grep -- Ma"))
    }

    @Test fun headTailWcSortUniq() {
        val r = res("b", "a", "a", "c 10", "c 2")
        assertEquals(listOf("b", "a"), run(r, "head 2"))
        assertEquals(listOf("b"), run(r, "head -n 1"))
        assertEquals(listOf("c 2"), run(r, "tail -1"))
        assertEquals(listOf("5"), run(r, "wc -l"))
        assertEquals(listOf("5 7 15"), run(r, "wc"))
        assertEquals(listOf("a", "a", "b", "c 10", "c 2"), run(r, "sort"))
        assertEquals(listOf("c 10", "c 2"), run(r, "sort -rn", "head 2"))
        assertEquals(listOf("   1 b", "   2 a", "   1 c 10", "   1 c 2"), run(r, "uniq -c"))
    }

    @Test fun stderrPassesThrough() {
        val r = CommandResult(listOf(OutputLine("oops", OutputLine.Kind.STDERR), OutputLine("x")))
        assertEquals(listOf("oops"), run(r, "grep zzz"))
    }

    @Test fun badFiltersAreRejectedNeverExecuted() {
        for (s in listOf("open chrome", "rm -rf", "", "head x", "grep", "grep -z a", "wc -x", "sort a", "uniq -x", "head -n 999999999"))
            assertTrue(s, Pipeline.parseFilter(s) is Pipeline.Parsed.Fail)
    }

    @Test fun completesFilterAfterPipe() {
        assertEquals(CompleteResult.Replace("apps | grep "), CommandCompleter.complete("apps | gr", listOf("apps", "grep")))
        assertEquals(CompleteResult.Replace("apps | head "), CommandCompleter.complete("apps |he", listOf("apps")))
        assertEquals(CompleteResult.None, CommandCompleter.complete("echo \"a|gr", listOf("echo")))
    }
}
