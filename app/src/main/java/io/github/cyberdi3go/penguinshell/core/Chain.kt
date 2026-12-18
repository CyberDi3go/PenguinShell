/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * 1.3.0: varias órdenes en una línea, como bash: `a; b`, `a && b`, `a || b`.
 * Se parte fuera de comillas y sin escapar; un `|` suelto sigue siendo tubería. Lógica pura.
 */
object Chain {
    const val MAX_SEGMENTS = 10

    enum class Op { SEQ, AND, OR }

    /** op = cómo se une con la orden anterior (la primera lleva SEQ). */
    data class Segment(val op: Op, val text: String)

    sealed class Result {
        /** Una sola orden: la línea sigue el camino de siempre. */
        data object Single : Result()
        data class Many(val segments: List<Segment>) : Result()
        data class Fail(val message: String) : Result()
    }

    fun split(line: String): Result {
        val segs = ArrayList<Segment>()
        val buf = StringBuilder()
        var op = Op.SEQ
        var quote: Char? = null
        var found = false
        var i = 0
        fun close(next: Op, token: String): String? {
            val t = buf.toString().trim()
            if (t.isEmpty()) return "syntax error near unexpected token '$token'"
            segs += Segment(op, t)
            buf.setLength(0)
            op = next
            found = true
            return null
        }
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\\' && i + 1 < line.length -> { buf.append(c).append(line[i + 1]); i++ }
                quote != null -> { if (c == quote) quote = null; buf.append(c) }
                c == '"' || c == '\'' -> { quote = c; buf.append(c) }
                c == ';' -> close(Op.SEQ, ";")?.let { return Result.Fail(it) }
                c == '&' && line.getOrNull(i + 1) == '&' -> { close(Op.AND, "&&")?.let { return Result.Fail(it) }; i++ }
                c == '|' && line.getOrNull(i + 1) == '|' -> { close(Op.OR, "||")?.let { return Result.Fail(it) }; i++ }
                else -> buf.append(c)
            }
            i++
        }
        if (!found) return Result.Single
        val last = buf.toString().trim()
        if (last.isEmpty()) {
            // `a;` al final es válido en bash; `a &&` no.
            if (op != Op.SEQ) return Result.Fail("syntax error: unexpected end of line")
        } else {
            segs += Segment(op, last)
        }
        if (segs.size > MAX_SEGMENTS) return Result.Fail("too many commands in one line (max $MAX_SEGMENTS)")
        return Result.Many(segs)
    }

    /** ¿Se ejecuta este tramo tras un código de salida [prev]? */
    fun shouldRun(op: Op, prev: Int): Boolean = when (op) {
        Op.SEQ -> true
        Op.AND -> prev == 0
        Op.OR -> prev != 0
    }

    /**
     * Ejecuta los tramos con [run] y junta la salida. Una acción de pantalla (abrir man, btop…)
     * corta la cadena; `clear` borra lo anterior y sigue.
     */
    fun run(segments: List<Segment>, run: (String) -> CommandResult): CommandResult {
        val lines = ArrayList<OutputLine>()
        var code = 0
        var cleared = false
        for (s in segments) {
            if (!shouldRun(s.op, code)) continue
            val r = run(s.text)
            code = r.exitCode
            when (r.action) {
                CommandResult.Action.NONE -> lines += r.lines
                CommandResult.Action.CLEAR_SCREEN -> { lines.clear(); lines += r.lines; cleared = true }
                else -> return r.copy(lines = lines + r.lines)
            }
        }
        val action = if (cleared) CommandResult.Action.CLEAR_SCREEN else CommandResult.Action.NONE
        return CommandResult(lines, code, action)
    }
}
