/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import android.content.Context
import androidx.core.content.edit
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.Pipeline
import java.math.BigDecimal

/**
 * 1.2.8: temporizador. Reutiliza NotifyCommand (mismo Notifier.schedule y mismo flujo de
 * permiso POST_NOTIFICATIONS): sin permisos nuevos ni cambios en el manifiesto.
 */
class TimerCommand(
    private val notify: Command = NotifyCommand(),
    private val clock: () -> Long = System::currentTimeMillis,
) : Command {
    override val name = "timer"
    override val summary = "Countdown timer with a notification"
    override val usage = "timer [10m [label]]"
    override val manual = """
        |timer — countdown timer
        |
        |  timer 25m            notify in 25 minutes (also 30s, 2h; max 24h)
        |  timer 10m pasta      with a label
        |  timer                time left on the last timer
        |Uses notifications. Approximate; cleared on reboot.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val p = ctx.appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (args.isEmpty()) {
            return CommandResult.ok(status(p.getLong(K_END, 0L), p.getString(K_LABEL, "").orEmpty(), clock()))
        }
        val delay = NotifyCommand.parseDelay(args[0])
            ?: return CommandResult.error("timer: invalid duration (e.g. 30s, 10m, 2h; max 24h)")
        val label = args.drop(1).joinToString(" ").trim().take(100)
        val text = if (label.isEmpty()) "Timer done (${args[0]})" else "Timer done: $label"
        val r = notify.execute(listOf("-t", args[0], text), ctx)
        if (r.action == CommandResult.Action.REQUEST_NOTIFICATIONS) {
            return r.copy(actionArg = retryLine(args))
        }
        if (r.exitCode != 0) return r
        p.edit {
            putLong(K_END, clock() + delay)
            putString(K_LABEL, label)
        }
        return CommandResult.info("Timer set: ${args[0]}" + if (label.isEmpty()) "." else " ($label).")
    }

    companion object {
        const val PREFS = "timer"
        private const val K_END = "end"
        private const val K_LABEL = "label"

        fun retryLine(args: List<String>): String =
            "timer " + args.joinToString(" ") { a ->
                if (a.any { it.isWhitespace() || it == '"' || it == '|' }) "'" + a.replace("'", "") + "'" else a
            }

        fun status(end: Long, label: String, now: Long): String {
            val left = end - now
            if (end <= 0L || left <= 0L) return "No timer running."
            val s = (left + 999) / 1000
            val txt = if (s >= 3600) "%d:%02d:%02d".format(java.util.Locale.ROOT, s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(java.util.Locale.ROOT, s / 60, s % 60)
            return "$txt left" + if (label.isEmpty()) "" else " ($label)"
        }
    }
}

/** seq: secuencias numéricas (enteros o decimales), como GNU seq pero acotado. */
class SeqCommand : Command {
    override val name = "seq"
    override val summary = "Muestra una serie de números"
    override val usage = "seq [primero [paso]] último"
    override val manual = """
        |seq — series de números
        |
        |  seq 5           1 2 3 4 5
        |  seq 2 5         del 2 al 5
        |  seq 10 -2 0     10 8 6 4 2 0
        |  seq 0 0.5 2     también con decimales
        |Máximo ${MAX} números. Úsalo con filtros: seq 100 | grep 7
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        generate(args).fold(
            onSuccess = { CommandResult(it.map { n -> org.nivoshell.penguinshell.core.OutputLine(n) }) },
            onFailure = { CommandResult.error("seq: ${it.message}") },
        )

    companion object {
        const val MAX = 10_000

        fun generate(args: List<String>): Result<List<String>> {
            if (args.isEmpty() || args.size > 3) return Result.failure(IllegalArgumentException("uso: seq [primero [paso]] último"))
            val nums = args.map { a ->
                (if (a.length <= 30) a.replace(',', '.').toBigDecimalOrNull() else null)
                    ?: return Result.failure(IllegalArgumentException("número no válido '${a.take(30)}'"))
            }
            val first = if (nums.size >= 2) nums[0] else BigDecimal.ONE
            val step = if (nums.size == 3) nums[1] else BigDecimal.ONE
            val last = nums.last()
            if (step.signum() == 0) return Result.failure(IllegalArgumentException("el paso no puede ser 0"))
            val out = ArrayList<String>()
            var v = first
            while (if (step.signum() > 0) v <= last else v >= last) {
                if (out.size >= MAX) return Result.failure(IllegalArgumentException("demasiados números (máximo $MAX)"))
                out += v.stripTrailingZeros().toPlainString()
                v += step
            }
            return Result.success(out)
        }
    }
}

/** rev: invierte el texto dado (por grafemas, emojis incluidos). También existe como filtro `| rev`. */
class RevCommand : Command {
    override val name = "rev"
    override val summary = "Da la vuelta a un texto"
    override val usage = "rev <texto>"
    override val manual = """
        |rev — da la vuelta a un texto
        |
        |  rev hola         aloh
        |  apps | rev       como filtro, da la vuelta a cada línea
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val t = args.joinToString(" ")
        if (t.isEmpty()) return CommandResult.error("Uso: $usage")
        return CommandResult.ok(Pipeline.reverseText(t.take(2000)))
    }
}
