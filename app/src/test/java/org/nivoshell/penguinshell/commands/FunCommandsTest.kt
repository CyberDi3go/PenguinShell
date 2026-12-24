package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.CommandsBootstrap
import org.nivoshell.penguinshell.core.ManualTexts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.util.Random

class FunCommandsTest {
    @Test fun figletDrawsAndWraps() {
        val one = FigletCommand.render("HI", 0)
        assertEquals(5, one.size)
        assertEquals("#   # #####", one[0])
        val wrapped = FigletCommand.render("HELLO WORLD", 20)
        assertTrue(wrapped.all { it.length <= 20 })
        assertTrue(wrapped.size > 5)
        assertEquals(5, FigletCommand.render("ñ", 0).size) // desconocido → '?'
    }

    @Test fun cowsayBubble() {
        val one = CowsayCommand.render("moo", 40)
        assertEquals(" _____", one[0]); assertEquals("< moo >", one[1]); assertEquals(" -----", one[2])
        val multi = CowsayCommand.render("a ".repeat(40), 20)
        assertTrue(multi[1].startsWith("/ ")); assertTrue(multi.any { it.startsWith("\\ ") })
        assertTrue(multi.all { it.length <= 40 })
    }

    @Test fun fortuneIsSpanish() {
        val en = Regex("\\b(the|and|with|your|you)\\b", RegexOption.IGNORE_CASE)
        assertTrue(FortuneCommand.SAYINGS.none { en.containsMatchIn(it) })
        assertTrue(FortuneCommand.pick() in FortuneCommand.SAYINGS)
    }

    @Test fun calendarLayout() {
        val nov = CalCommand.render(YearMonth.of(2026, 11), LocalDate.of(2026, 11, 24))
        assertEquals("       noviembre 2026", nov[0])
        assertEquals(" lu  ma  mi  ju  vi  sá  do", nov[1])
        assertEquals("                          1", nov[2]) // 1-nov-2026 es domingo
        assertTrue(nov.any { it.contains("[24]") })
        val today = LocalDate.of(2026, 11, 24)
        assertEquals(YearMonth.of(2026, 11), CalCommand.parse(emptyList(), today))
        assertEquals(YearMonth.of(2027, 3), CalCommand.parse(listOf("3", "2027"), today))
        assertNull(CalCommand.parse(listOf("13"), today))
        assertNull(CalCommand.parse(listOf("x"), today))
        assertNull(CalCommand.parse(listOf("1", "2", "3"), today))
    }

    @Test fun stopwatchStates() {
        var s = StopwatchCommand.State(0, -1)
        s = StopwatchCommand.step(s, "start", 1_000)!!.first
        assertEquals("00:00:05.0", StopwatchCommand.step(s, null, 6_000)!!.second)
        s = StopwatchCommand.step(s, "stop", 11_500)!!.first
        assertEquals("00:00:10.5 (parado)", StopwatchCommand.step(s, null, 99_999)!!.second)
        s = StopwatchCommand.step(s, "start", 20_000)!!.first
        assertEquals("00:00:12.5", StopwatchCommand.step(s, "lap", 22_000)!!.second)
        assertEquals("00:00:00 reset", StopwatchCommand.step(s, "reset", 0)!!.second)
        assertNull(StopwatchCommand.step(s, "bogus", 0))
        assertEquals("01:00:00", StopwatchCommand.format(3_600_000))
        assertEquals("00:00:00.0", StopwatchCommand.format(-5))
    }

    @Test fun randRanges() {
        val r = Random(42)
        repeat(500) {
            assertTrue(RandCommand.roll(listOf("6"), r)!!.toInt() in 1..6)
            assertTrue(RandCommand.roll(listOf("-3", "3"), r)!!.toInt() in -3..3)
            assertTrue(RandCommand.roll(emptyList(), r)!!.toInt() in 1..100)
        }
        assertTrue(RandCommand.roll(listOf("coin"), r) in setOf("cara", "cruz"))
        assertTrue(RandCommand.roll(listOf("3d6"), r)!!.contains(" = "))
        assertEquals("1", RandCommand.roll(listOf("1"), r))
        for (bad in listOf(listOf("0"), listOf("x"), listOf("5", "1"), listOf("99d6"), listOf("2d1"), listOf("a", "b", "c")))
            assertNull(bad.toString(), RandCommand.roll(bad, r))
    }

    @Test fun base64RoundTrip() {
        assertEquals("aGVsbG8gd29ybGQ=", Base64Command.transform("hello world", false))
        assertEquals("hello world", Base64Command.transform("aGVsbG8gd29ybGQ=", true))
        assertNull(Base64Command.transform("@@@", true))
    }

    @Test fun everyCommandHasSpanishManual() {
        val en = Regex("\\b(the|and|with|your|you)\\b", RegexOption.IGNORE_CASE)
        val reg = CommandsBootstrap.buildRegistry()
        for (n in listOf("cal", "stopwatch", "sw", "rand", "dice", "coin", "figlet", "banner", "cowsay", "fortune", "sl", "uuidgen", "base64")) {
            val c = assertNotNullCmd(reg.find(n), n)
            assertTrue(n, c.manual.isNotBlank())
            assertTrue(n, !en.containsMatchIn(c.manual + c.summary + c.usage))
        }
        assertTrue(ManualTexts.render(reg, "pipe").contains("grep"))
    }

    private fun <T> assertNotNullCmd(v: T?, n: String): T { assertNotNull(n, v); return v!! }
}
