/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import androidx.core.content.edit
import android.content.Context
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.TextLayout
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
    override val summary = "Letras ASCII grandes"
    override val usage = "figlet <texto>"
    override val manual = """
        |figlet — letras ASCII grandes
        |
        |  figlet <texto>  dibuja el texto con letras de 5 líneas (A-Z, 0-9, . , ! ? - : / espacio)
        |
        |Hasta 40 caracteres. Un texto largo se ajusta al ancho de la pantalla.
        |Los caracteres desconocidos se dibujan como '?'.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val text = args.joinToString(" ").trim()
        if (text.isEmpty()) return CommandResult.error("figlet: uso: figlet <texto>")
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
    override val summary = "Una vaca dice tu texto"
    override val usage = "cowsay <texto>"
    override val manual = """
        |cowsay — una vaca que habla
        |
        |  cowsay <texto>     la vaca lo dice
        |  fortune | cowsay   no se puede: las tuberías solo admiten filtros (mira man pipe)
        |  cowsay             la vaca dice una frase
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
    override val summary = "Una frase friki al azar"
    override val manual = "fortune — muestra una frase friki corta al azar (lista sin conexión)."

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult.ok(*TextLayout.wrap(pick(), ctx.columns).toTypedArray())

    companion object {
        val SAYINGS = listOf(
            "No hay lugar como 127.0.0.1.",
            "En mi máquina funciona.",
            "¿Has probado a apagarlo y volverlo a encender?",
            "sudo hazme un bocadillo.",
            "Los programadores de verdad cuentan desde 0.",
            "Mantén la calma y lee el manual.",
            "Semanas programando pueden ahorrarte horas de planificación.",
            "Un escritorio limpio es señal de una papelera llena.",
            "Para entender la recursividad, primero entiende la recursividad.",
            "rm -rf no es una estrategia de copias de seguridad.",
            "La nube es solo el ordenador de otra persona.",
            "¿Cielo despejado esta noche? Apunta el telescopio hacia arriba.",
            "Todo meteorito es más viejo que las rocas más antiguas de la Tierra.",
            "Ctrl+C, Ctrl+V: los amigos más antiguos del ingeniero.",
            "Hablar es fácil. Enséñame los registros.",
            "Funcionar sin conexión es una ventaja.",
            "Cifra siempre tus copias. Y luego pruébalas.",
            "Menos permisos, menos problemas.",
            "El mejor launcher es el que nunca notas.",
            "Hola, mundo. Adiós, programas de relleno.",
        )
        private val rng = SecureRandom()
        fun pick(): String = SAYINGS[rng.nextInt(SAYINGS.size)]
    }
}

class SlCommand : Command {
    override val name = "sl"
    override val summary = "Locomotora de vapor (¿querías decir ls?)"
    override val manual = "sl — un trenecito de vapor para cuando escribes mal ls. Prueba 'apps' para ver las apps."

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
            "¡Chu, chu! ¿Querías decir 'apps'?",
        )
    }
}

class CalCommand : Command {
    override val name = "cal"
    override val summary = "Calendario del mes"
    override val usage = "cal [mes] [año]"
    override val manual = """
        |cal — calendario del mes (las semanas empiezan en lunes)
        |
        |  cal              este mes, con hoy marcado entre []
        |  cal 12           diciembre de este año
        |  cal 3 2027       marzo de 2027
        |  cal 2027         no se puede: indica también el mes
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val today = LocalDate.now()
        val ym = parse(args, today) ?: return CommandResult.error("cal: uso: cal [mes 1-12] [año 1-9999]")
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
            val title = "${ym.month.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es"))} ${ym.year}"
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
    override val summary = "Cronómetro sencillo"
    override val usage = "stopwatch [start|stop|lap|reset]"
    override val manual = """
        |stopwatch — cronómetro sencillo (alias: sw)
        |
        |  stopwatch          muestra el tiempo
        |  stopwatch start    empieza o sigue
        |  stopwatch stop     lo para
        |  stopwatch lap      muestra el tiempo sin pararlo
        |  stopwatch reset    vuelve a 00:00:00
        |
        |Sigue contando con el launcher cerrado. Sin alarmas ni notificaciones.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val p = ctx.appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val s = State(p.getLong(K_ACC, 0L), p.getLong(K_START, -1L))
        val now = System.currentTimeMillis()
        val (next, msg) = step(s, args.firstOrNull()?.lowercase(), now) ?: return CommandResult.error("stopwatch: uso: $usage")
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
            null, "status", "lap" -> s to "${format(s.elapsed(now))}${if (s.running) "" else " (parado)"}"
            "start" -> if (s.running) s to "${format(s.elapsed(now))} (ya está en marcha)"
                else State(s.accumulated, now) to "${format(s.accumulated)} en marcha"
            "stop" -> if (!s.running) s to "${format(s.accumulated)} (parado)"
                else State(s.elapsed(now), -1) to "${format(s.elapsed(now))} parado"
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
    override val summary = "Número al azar, dados o cara o cruz"
    override val usage = "rand [máx] | rand <mín> <máx> | rand NdM | rand coin"
    override val manual = """
        |rand — números al azar (mira también: dice, coin)
        |
        |  rand          1-100
        |  rand 6        1-6
        |  rand 10 20    10-20
        |  rand 2d6      tira dos dados de seis caras (hasta 20d1000)
        |  rand coin     cara o cruz (también: coin)
        |  dice          tira 1d6
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        roll(args, java.util.Random(rng.nextLong()))?.let { CommandResult.ok(it) }
            ?: CommandResult.error("rand: uso: $usage")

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
    override val summary = "Tira dados (por defecto 1d6)"
    override val usage = "dice [NdM]"
    override val manual = "dice — tira dados. dice = 1d6, dice 2d20 = dos dados de 20 caras. Igual que rand NdM."
    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        RandCommand().execute(if (args.isEmpty()) listOf("1d6") else args, ctx)
}

class CoinCommand : Command {
    override val name = "coin"
    override val summary = "Lanza una moneda"
    override val manual = "coin — lanza una moneda: cara o cruz."
    override fun execute(args: List<String>, ctx: CommandContext): CommandResult = RandCommand().execute(listOf("coin"), ctx)
}

class UuidgenCommand : Command {
    override val name = "uuidgen"
    override val summary = "UUID al azar (v4)"
    override val manual = "uuidgen — muestra un UUID al azar de la versión 4."
    override fun execute(args: List<String>, ctx: CommandContext): CommandResult = CommandResult.ok(UUID.randomUUID().toString())
}

class Base64Command : Command {
    override val name = "base64"
    override val summary = "Codifica o descodifica texto en Base64"
    override val usage = "base64 [-d] <texto>"
    override val manual = """
        |base64 — texto en Base64 (UTF-8)
        |
        |  base64 <texto>      codifica
        |  base64 -d <datos>   descodifica
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val decode = args.firstOrNull() == "-d" || args.firstOrNull() == "--decode"
        val text = (if (decode) args.drop(1) else args).joinToString(" ")
        if (text.isEmpty()) return CommandResult.error("base64: uso: $usage")
        return transform(text.take(4096), decode)?.let { CommandResult.ok(*TextLayout.wrap(it, ctx.columns).toTypedArray()) }
            ?: CommandResult.error("base64: datos no válidos")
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
