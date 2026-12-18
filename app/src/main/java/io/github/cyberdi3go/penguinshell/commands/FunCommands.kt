/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import androidx.core.content.edit
import android.content.Context
import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.core.TextLayout
import java.security.SecureRandom
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Base64
import java.util.Locale
import java.util.UUID

/* 1.2.7: comandos offline y frikis. Lógica pura en los companion (testeable en JVM), sin permisos. */

class FigletCommand : Command {
    override val name = "figlet"
    override val aliases = listOf("banner")
    override val summary = "Big ASCII letters"
    override val usage = "figlet <text>"
    override val manual = """
        |figlet — big ASCII letters
        |
        |  figlet <text>   draw text with a 5-line font (A-Z, 0-9, . , ! ? - : / space)
        |
        |Up to 40 characters. Long text wraps to the screen width.
        |Unknown characters are drawn as '?'.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val text = args.joinToString(" ").trim()
        if (text.isEmpty()) return CommandResult.error("figlet: usage: figlet <text>")
        return CommandResult.ok(*render(text.take(MAX_CHARS), ctx.columns).toTypedArray())
    }

    companion object {
        const val MAX_CHARS = 40
        private val FONT: Map<Char, List<String>> = mapOf(
            'A' to listOf(" ### ", "#   #", "#####", "#   #", "#   #"),
            'B' to listOf("#### ", "#   #", "#### ", "#   #", "#### "),
            'C' to listOf(" ####", "#    ", "#    ", "#    ", " ####"),
            'D' to listOf("#### ", "#   #", "#   #", "#   #", "#### "),
            'E' to listOf("#####", "#    ", "#### ", "#    ", "#####"),
            'F' to listOf("#####", "#    ", "#### ", "#    ", "#    "),
            'G' to listOf(" ####", "#    ", "#  ##", "#   #", " ####"),
            'H' to listOf("#   #", "#   #", "#####", "#   #", "#   #"),
            'I' to listOf("#####", "  #  ", "  #  ", "  #  ", "#####"),
            'J' to listOf("#####", "   # ", "   # ", "#  # ", " ##  "),
            'K' to listOf("#   #", "#  # ", "###  ", "#  # ", "#   #"),
            'L' to listOf("#    ", "#    ", "#    ", "#    ", "#####"),
            'M' to listOf("#   #", "## ##", "# # #", "#   #", "#   #"),
            'N' to listOf("#   #", "##  #", "# # #", "#  ##", "#   #"),
            'O' to listOf(" ### ", "#   #", "#   #", "#   #", " ### "),
            'P' to listOf("#### ", "#   #", "#### ", "#    ", "#    "),
            'Q' to listOf(" ### ", "#   #", "# # #", "#  # ", " ## #"),
            'R' to listOf("#### ", "#   #", "#### ", "#  # ", "#   #"),
            'S' to listOf(" ####", "#    ", " ### ", "    #", "#### "),
            'T' to listOf("#####", "  #  ", "  #  ", "  #  ", "  #  "),
            'U' to listOf("#   #", "#   #", "#   #", "#   #", " ### "),
            'V' to listOf("#   #", "#   #", "#   #", " # # ", "  #  "),
            'W' to listOf("#   #", "#   #", "# # #", "## ##", "#   #"),
            'X' to listOf("#   #", " # # ", "  #  ", " # # ", "#   #"),
            'Y' to listOf("#   #", " # # ", "  #  ", "  #  ", "  #  "),
            'Z' to listOf("#####", "   # ", "  #  ", " #   ", "#####"),
            '0' to listOf(" ### ", "#  ##", "# # #", "##  #", " ### "),
            '1' to listOf("  #  ", " ##  ", "  #  ", "  #  ", " ### "),
            '2' to listOf(" ### ", "#   #", "  ## ", " #   ", "#####"),
            '3' to listOf("#### ", "    #", " ### ", "    #", "#### "),
            '4' to listOf("#   #", "#   #", "#####", "    #", "    #"),
            '5' to listOf("#####", "#    ", "#### ", "    #", "#### "),
            '6' to listOf(" ### ", "#    ", "#### ", "#   #", " ### "),
            '7' to listOf("#####", "    #", "   # ", "  #  ", "  #  "),
            '8' to listOf(" ### ", "#   #", " ### ", "#   #", " ### "),
            '9' to listOf(" ### ", "#   #", " ####", "    #", " ### "),
            ' ' to listOf("   ", "   ", "   ", "   ", "   "),
            '.' to listOf(" ", " ", " ", " ", "#"),
            ',' to listOf("  ", "  ", "  ", " #", "# "),
            '!' to listOf("#", "#", "#", " ", "#"),
            '?' to listOf(" ### ", "#   #", "  ## ", "     ", "  #  "),
            '-' to listOf("   ", "   ", "###", "   ", "   "),
            ':' to listOf(" ", "#", " ", "#", " "),
            '/' to listOf("    #", "   # ", "  #  ", " #   ", "#    "),
        )

        private fun glyph(c: Char): List<String> = FONT[c.uppercaseChar()] ?: FONT.getValue('?')

        /** Dibuja el texto; parte en bloques que quepan en [columns] (0 = sin límite). */
        fun render(text: String, columns: Int): List<String> {
            val out = ArrayList<String>()
            val rows = Array(5) { StringBuilder() }
            fun flush() {
                if (rows[0].isEmpty()) return
                if (out.isNotEmpty()) out += ""
                rows.forEach { out += it.toString().trimEnd(); it.clear() }
            }
            for (c in text) {
                val g = glyph(c)
                val w = g[0].length + 1
                if (columns > 0 && rows[0].isNotEmpty() && rows[0].length + w > columns) flush()
                for (i in 0 until 5) rows[i].append(g[i]).append(' ')
            }
            flush()
            return out
        }
    }
}

class CowsayCommand : Command {
    override val name = "cowsay"
    override val summary = "A cow says your text"
    override val usage = "cowsay <text>"
    override val manual = """
        |cowsay — a talking cow
        |
        |  cowsay <text>      the cow says it
        |  fortune | cowsay   not supported: pipes only take filters (see man pipe)
        |  cowsay             the cow says a fortune
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val text = args.joinToString(" ").ifBlank { FortuneCommand.pick() }
        return CommandResult.ok(*render(text.take(500), ctx.columns).toTypedArray())
    }

    companion object {
        private val COW = listOf(
            "        \\   ^__^",
            "         \\  (oo)\\_______",
            "            (__)\\       )\\/\\",
            "                ||----w |",
            "                ||     ||",
        )

        fun render(text: String, columns: Int): List<String> {
            val width = (if (columns > 0) columns - 4 else 36).coerceIn(10, 40)
            val lines = TextLayout.wrap(text.replace('\n', ' '), width).ifEmpty { listOf("") }
            val w = lines.maxOf { it.length }
            val out = ArrayList<String>()
            out += " " + "_".repeat(w + 2)
            if (lines.size == 1) {
                out += "< ${lines[0].padEnd(w)} >"
            } else {
                lines.forEachIndexed { i, l ->
                    val (a, b) = when (i) { 0 -> "/" to "\\"; lines.lastIndex -> "\\" to "/"; else -> "|" to "|" }
                    out += "$a ${l.padEnd(w)} $b"
                }
            }
            out += " " + "-".repeat(w + 2)
            out += COW
            return out
        }
    }
}

class FortuneCommand : Command {
    override val name = "fortune"
    override val summary = "A random geek fortune"
    override val manual = "fortune — print a random short geek saying (offline list)."

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult.ok(*TextLayout.wrap(pick(), ctx.columns).toTypedArray())

    companion object {
        val SAYINGS = listOf(
            "There's no place like 127.0.0.1.",
            "It works on my machine.",
            "Have you tried turning it off and on again?",
            "sudo make me a sandwich.",
            "Real programmers count from 0.",
            "Keep calm and read the man page.",
            "Weeks of coding can save you hours of planning.",
            "A clean desk is a sign of a full trash folder.",
            "To understand recursion, first understand recursion.",
            "rm -rf is not a backup strategy.",
            "The cloud is just someone else's computer.",
            "Clear skies tonight? Point the telescope up.",
            "Every meteorite is older than the Earth's oldest rocks.",
            "Ctrl+C, Ctrl+V: the engineer's oldest friends.",
            "Talk is cheap. Show me the logs.",
            "Offline is a feature.",
            "Always encrypt your backups. Then test them.",
            "Fewer permissions, fewer problems.",
            "The best launcher is the one you never notice.",
            "Hello, world. Goodbye, bloatware.",
        )
        private val rng = SecureRandom()
        fun pick(): String = SAYINGS[rng.nextInt(SAYINGS.size)]
    }
}

class SlCommand : Command {
    override val name = "sl"
    override val summary = "Steam locomotive (you meant ls?)"
    override val manual = "sl — a little steam train for when you mistype ls. Try 'apps' to list apps."

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult.ok(*TRAIN.toTypedArray()).copy(action = CommandResult.Action.OPEN_SL)

    companion object {
        val TRAIN = listOf(
            "      ====        ________",
            "  _D _|  |_______/        \\__I_I",
            "   |(_)---  |   H\\________/ |  |",
            "   /     |  |   H  |  |     |  |",
            "  |      |  |   H  |__--------|",
            "  |_______|_|___H__/__|_____/[]",
            "   \\_/   \\_O=====O=====O=====O/",
            "",
            "Choo choo! Did you mean 'apps'?",
        )
    }
}

class CalCommand : Command {
    override val name = "cal"
    override val summary = "Month calendar"
    override val usage = "cal [month] [year]"
    override val manual = """
        |cal — month calendar (weeks start on Monday)
        |
        |  cal              this month, today marked with []
        |  cal 12           December of this year
        |  cal 3 2027       March 2027
        |  cal 2027         not supported: give a month too
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val today = LocalDate.now()
        val ym = parse(args, today) ?: return CommandResult.error("cal: usage: cal [month 1-12] [year 1-9999]")
        return CommandResult.ok(*render(ym, today).toTypedArray())
    }

    companion object {
        fun parse(args: List<String>, today: LocalDate): YearMonth? {
            val m = args.getOrNull(0)?.toIntOrNull() ?: if (args.isEmpty()) today.monthValue else return null
            val y = args.getOrNull(1)?.toIntOrNull() ?: if (args.size < 2) today.year else return null
            if (args.size > 2 || m !in 1..12 || y !in 1..9999) return null
            return YearMonth.of(y, m)
        }

        fun render(ym: YearMonth, today: LocalDate?): List<String> {
            val title = "${ym.month.getDisplayName(TextStyle.FULL, Locale.US)} ${ym.year}"
            val out = ArrayList<String>()
            val width = 7 * 4
            out += " ".repeat(((width - title.length) / 2).coerceAtLeast(0)) + title
            out += " Mo  Tu  We  Th  Fr  Sa  Su"
            val row = StringBuilder()
            val lead = ym.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value
            repeat(lead) { row.append("    ") }
            for (d in 1..ym.lengthOfMonth()) {
                val dd = d.toString().padStart(2)
                row.append(if (today == ym.atDay(d)) "[$dd]" else " $dd ")
                if ((lead + d) % 7 == 0) { out += row.toString().trimEnd(); row.clear() }
            }
            if (row.isNotEmpty()) out += row.toString().trimEnd()
            return out
        }
    }
}

class StopwatchCommand : Command {
    override val name = "stopwatch"
    override val aliases = listOf("sw")
    override val summary = "Simple stopwatch"
    override val usage = "stopwatch [start|stop|lap|reset]"
    override val manual = """
        |stopwatch — simple stopwatch (alias: sw)
        |
        |  stopwatch          show elapsed time
        |  stopwatch start    start or resume
        |  stopwatch stop     pause
        |  stopwatch lap      show elapsed time and keep running
        |  stopwatch reset    back to 00:00:00
        |
        |It keeps running while the launcher is closed. No alarms, no notifications.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val p = ctx.appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val s = State(p.getLong(K_ACC, 0L), p.getLong(K_START, -1L))
        val now = System.currentTimeMillis()
        val (next, msg) = step(s, args.firstOrNull()?.lowercase(), now) ?: return CommandResult.error("stopwatch: usage: $usage")
        if (next != s) p.edit { putLong(K_ACC, next.accumulated); putLong(K_START, next.startedAt) }
        return CommandResult.ok(msg)
    }

    data class State(val accumulated: Long, val startedAt: Long) {
        val running get() = startedAt >= 0
        fun elapsed(now: Long) = accumulated + if (running) (now - startedAt).coerceAtLeast(0) else 0
    }

    companion object {
        private const val PREFS = "stopwatch"
        private const val K_ACC = "acc"
        private const val K_START = "start"

        fun step(s: State, op: String?, now: Long): Pair<State, String>? = when (op) {
            null, "status", "lap" -> s to "${format(s.elapsed(now))}${if (s.running) "" else " (stopped)"}"
            "start" -> if (s.running) s to "${format(s.elapsed(now))} (already running)"
                else State(s.accumulated, now) to "${format(s.accumulated)} started"
            "stop" -> if (!s.running) s to "${format(s.accumulated)} (stopped)"
                else State(s.elapsed(now), -1) to "${format(s.elapsed(now))} stopped"
            "reset" -> State(0, -1) to "00:00:00 reset"
            else -> null
        }

        fun format(ms: Long): String {
            val t = ms.coerceAtLeast(0) / 1000
            val base = String.format(Locale.ROOT, "%02d:%02d:%02d", t / 3600, (t % 3600) / 60, t % 60)
            return if (t < 3600) base + String.format(Locale.ROOT, ".%d", (ms.coerceAtLeast(0) % 1000) / 100) else base
        }
    }
}

class RandCommand : Command {
    override val name = "rand"
    override val summary = "Random number, dice roll or coin flip"
    override val usage = "rand [max] | rand <min> <max> | rand NdM | rand coin"
    override val manual = """
        |rand — random numbers (see also: dice, coin)
        |
        |  rand          1-100
        |  rand 6        1-6
        |  rand 10 20    10-20
        |  rand 2d6      roll two six-sided dice (up to 20d1000)
        |  rand coin     heads or tails (also: coin)
        |  dice          roll 1d6
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        roll(args, java.util.Random(rng.nextLong()))?.let { CommandResult.ok(it) }
            ?: CommandResult.error("rand: usage: $usage")

    companion object {
        private val rng = SecureRandom()
        private val DICE = Regex("(\\d{1,2})?d(\\d{1,4})", RegexOption.IGNORE_CASE)

        fun roll(args: List<String>, r: java.util.Random): String? {
            val a = args.map { it.lowercase() }
            return when {
                a.isEmpty() -> (1 + r.nextInt(100)).toString()
                a == listOf("coin") -> if (r.nextBoolean()) "heads" else "tails"
                a.size == 1 && DICE.matches(a[0]) -> {
                    val m = DICE.matchEntire(a[0])!!
                    val n = m.groupValues[1].ifEmpty { "1" }.toInt(); val f = m.groupValues[2].toInt()
                    if (n !in 1..20 || f !in 2..1000) return null
                    val rolls = List(n) { 1 + r.nextInt(f) }
                    if (n == 1) rolls[0].toString() else "${rolls.joinToString(" + ")} = ${rolls.sum()}"
                }
                a.size == 1 -> a[0].toLongOrNull()?.takeIf { it in 1..1_000_000_000L }?.let { (1 + (r.nextDouble() * it).toLong().coerceAtMost(it - 1)).toString() }
                a.size == 2 -> {
                    val lo = a[0].toLongOrNull() ?: return null; val hi = a[1].toLongOrNull() ?: return null
                    if (lo > hi || hi - lo > 1_000_000_000L || lo < -1_000_000_000L) return null
                    (lo + (r.nextDouble() * (hi - lo + 1)).toLong().coerceAtMost(hi - lo)).toString()
                }
                else -> null
            }
        }
    }
}

class DiceCommand : Command {
    override val name = "dice"
    override val summary = "Roll dice (default 1d6)"
    override val usage = "dice [NdM]"
    override val manual = "dice — roll dice. dice = 1d6, dice 2d20 = two 20-sided dice. Same as rand NdM."
    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        RandCommand().execute(if (args.isEmpty()) listOf("1d6") else args, ctx)
}

class CoinCommand : Command {
    override val name = "coin"
    override val summary = "Flip a coin"
    override val manual = "coin — flip a coin: heads or tails."
    override fun execute(args: List<String>, ctx: CommandContext): CommandResult = RandCommand().execute(listOf("coin"), ctx)
}

class UuidgenCommand : Command {
    override val name = "uuidgen"
    override val summary = "Random UUID (v4)"
    override val manual = "uuidgen — print a random version 4 UUID."
    override fun execute(args: List<String>, ctx: CommandContext): CommandResult = CommandResult.ok(UUID.randomUUID().toString())
}

class Base64Command : Command {
    override val name = "base64"
    override val summary = "Encode or decode Base64 text"
    override val usage = "base64 [-d] <text>"
    override val manual = """
        |base64 — Base64 text (UTF-8)
        |
        |  base64 <text>      encode
        |  base64 -d <data>   decode
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val decode = args.firstOrNull() == "-d" || args.firstOrNull() == "--decode"
        val text = (if (decode) args.drop(1) else args).joinToString(" ")
        if (text.isEmpty()) return CommandResult.error("base64: usage: $usage")
        return transform(text.take(4096), decode)?.let { CommandResult.ok(*TextLayout.wrap(it, ctx.columns).toTypedArray()) }
            ?: CommandResult.error("base64: invalid input")
    }

    companion object {
        fun transform(text: String, decode: Boolean): String? = try {
            if (decode) {
                val bytes = Base64.getDecoder().decode(text.filterNot { it.isWhitespace() })
                val s = String(bytes, Charsets.UTF_8)
                if (s.any { it.isISOControl() && it != '\n' && it != '\t' }) null else s
            } else Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))
        } catch (_: IllegalArgumentException) { null }
    }
}
