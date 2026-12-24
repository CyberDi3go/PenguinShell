/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import java.util.Locale

/**
 * 1.2.7: tuberías de texto («cmd | grep x | head 5»). Solo filtros internos y puros:
 * nunca se ejecuta otro comando a la derecha de «|». STDERR pasa sin filtrar.
 */
object Pipeline {
    const val MAX_STAGES = 8
    /** 1.2.12: tope de líneas que entran en una tubería (sort/uniq/wc no se disparan). */
    const val MAX_INPUT_LINES = 50_000
    val FILTERS = listOf("grep", "head", "tail", "wc", "sort", "uniq", "rev", "tr")

    sealed class Filter {
        data class Grep(val pattern: String, val ignoreCase: Boolean, val invert: Boolean, val count: Boolean) : Filter()
        data class Head(val n: Int) : Filter()
        data class Tail(val n: Int) : Filter()
        data class Wc(val mode: Char) : Filter() // 'a' = all, 'l', 'w', 'c'
        data class Sort(val reverse: Boolean, val numeric: Boolean) : Filter()
        data class Uniq(val count: Boolean) : Filter()
        data object Rev : Filter()
        /** from/to son listas de code points ya expandidas (rangos a-z). to vacío + delete = borrar. */
        data class Tr(val from: List<Int>, val to: List<Int>, val delete: Boolean) : Filter()
    }

    sealed class Parsed {
        data class Ok(val filter: Filter) : Parsed()
        data class Fail(val message: String) : Parsed()
    }

    /** Parte por «|» fuera de comillas y sin escapar. Una sola etapa = sin tubería. */
    fun split(line: String): List<String> {
        val out = ArrayList<String>()
        val buf = StringBuilder()
        var quote: Char? = null
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\\' && i + 1 < line.length -> { buf.append(c).append(line[i + 1]); i += 2; continue }
                quote != null -> { if (c == quote) quote = null; buf.append(c) }
                c == '"' || c == '\'' -> { quote = c; buf.append(c) }
                c == '|' -> { out += buf.toString().trim(); buf.clear() }
                else -> buf.append(c)
            }
            i++
        }
        out += buf.toString().trim()
        return out
    }

    fun parseFilter(segment: String): Parsed {
        val t = Tokenizer.parse(segment)
        if (t.unclosedQuote) return Parsed.Fail("pipe: comillas sin cerrar")
        val tok = t.tokens
        if (tok.isEmpty()) return Parsed.Fail("pipe: falta la orden después de '|'")
        val name = tok[0].lowercase(Locale.ROOT)
        val args = tok.drop(1)
        return when (name) {
            "grep" -> grep(args)
            "head" -> count(args, "head")?.let { Parsed.Ok(Filter.Head(it)) } ?: Parsed.Fail("head: uso: head [-n] N")
            "tail" -> count(args, "tail")?.let { Parsed.Ok(Filter.Tail(it)) } ?: Parsed.Fail("tail: uso: tail [-n] N")
            "wc" -> when (args.singleOrNull() ?: if (args.isEmpty()) "" else "?") {
                "" -> Parsed.Ok(Filter.Wc('a'))
                "-l" -> Parsed.Ok(Filter.Wc('l'))
                "-w" -> Parsed.Ok(Filter.Wc('w'))
                "-c", "-m" -> Parsed.Ok(Filter.Wc('c'))
                else -> Parsed.Fail("wc: uso: wc [-l|-w|-c]")
            }
            "sort" -> {
                val flags = args.joinToString("").replace("-", "")
                if (args.any { !it.startsWith("-") } || flags.any { it != 'r' && it != 'n' }) Parsed.Fail("sort: uso: sort [-r] [-n]")
                else Parsed.Ok(Filter.Sort('r' in flags, 'n' in flags))
            }
            "uniq" -> when {
                args.isEmpty() -> Parsed.Ok(Filter.Uniq(false))
                args == listOf("-c") -> Parsed.Ok(Filter.Uniq(true))
                else -> Parsed.Fail("uniq: uso: uniq [-c]")
            }
            "rev" -> if (args.isEmpty()) Parsed.Ok(Filter.Rev) else Parsed.Fail("rev: uso: rev")
            "tr" -> tr(args)
            else -> Parsed.Fail("pipe: '${name.take(30)}' no puede ir detrás de '|'. Filtros: ${FILTERS.joinToString(", ")}")
        }
    }

    private fun grep(args: List<String>): Parsed {
        var i = false; var v = false; var c = false
        val rest = ArrayList<String>()
        var endFlags = false
        for (a in args) {
            if (!endFlags && a == "--") { endFlags = true; continue }
            if (!endFlags && a.length > 1 && a.startsWith("-") && rest.isEmpty()) {
                for (f in a.drop(1)) when (f) {
                    'i' -> i = true
                    'v' -> v = true
                    'c' -> c = true
                    else -> return Parsed.Fail("grep: opción desconocida -$f. Uso: grep [-i] [-v] [-c] texto")
                }
            } else rest += a
        }
        if (rest.isEmpty()) return Parsed.Fail("grep: uso: grep [-i] [-v] [-c] texto")
        return Parsed.Ok(Filter.Grep(rest.joinToString(" "), i, v, c))
    }

    private const val TR_USAGE = "tr: uso: tr GRUPO1 GRUPO2  o  tr -d GRUPO (valen rangos como a-z)"
    private const val MAX_SET = 4096

    private fun tr(args: List<String>): Parsed {
        val delete = args.firstOrNull() == "-d"
        val rest = if (delete) args.drop(1) else args
        if (delete && rest.size != 1 || !delete && rest.size != 2) return Parsed.Fail(TR_USAGE)
        val from = expandSet(rest[0]) ?: return Parsed.Fail(TR_USAGE)
        val to = if (delete) emptyList() else expandSet(rest[1]) ?: return Parsed.Fail(TR_USAGE)
        if (from.isEmpty() || !delete && to.isEmpty()) return Parsed.Fail(TR_USAGE)
        return Parsed.Ok(Filter.Tr(from, to, delete))
    }

    /** Expande «a-z0-9_» a code points. null si es demasiado grande o un rango va al revés. */
    internal fun expandSet(set: String): List<Int>? {
        val cps = set.codePoints().toArray()
        val out = ArrayList<Int>()
        var i = 0
        while (i < cps.size) {
            if (i + 2 < cps.size && cps[i + 1] == '-'.code) {
                val a = cps[i]; val b = cps[i + 2]
                if (b < a || b - a >= MAX_SET) return null
                for (c in a..b) out += c
                i += 3
            } else {
                out += cps[i]; i++
            }
            if (out.size > MAX_SET) return null
        }
        return out
    }

    internal fun reverseText(s: String): String {
        val it = java.text.BreakIterator.getCharacterInstance(Locale.ROOT)
        it.setText(s)
        val parts = ArrayList<String>()
        var start = it.first()
        var end = it.next()
        while (end != java.text.BreakIterator.DONE) {
            parts += s.substring(start, end)
            start = end; end = it.next()
        }
        return parts.asReversed().joinToString("")
    }

    internal fun translate(s: String, f: Filter.Tr): String {
        val map = HashMap<Int, Int>()
        if (!f.delete) f.from.forEachIndexed { i, c -> if (c !in map) map[c] = f.to[minOf(i, f.to.lastIndex)] }
        val del = if (f.delete) f.from.toHashSet() else emptySet()
        val sb = StringBuilder(s.length)
        s.codePoints().forEach { c ->
            if (c in del) return@forEach
            sb.appendCodePoint(map[c] ?: c)
        }
        return sb.toString()
    }

    private fun count(args: List<String>, name: String): Int? {
        val a = when {
            args.isEmpty() -> return 10
            args.size == 1 && args[0].startsWith("-n") && args[0].length > 2 -> args[0].drop(2)
            args.size == 1 && args[0].startsWith("-") -> args[0].drop(1)
            args.size == 1 -> args[0]
            args.size == 2 && args[0] == "-n" -> args[1]
            else -> return null
        }
        return a.toIntOrNull()?.takeIf { it in 0..100_000 }
    }

    /** Aplica los filtros a las líneas de salida (STDOUT/INFO). Las de error van delante, sin tocar. */
    fun apply(result: CommandResult, filters: List<Filter>): CommandResult {
        val errors = result.lines.filter { it.kind == OutputLine.Kind.STDERR }
        var lines = result.lines.asSequence().filter { it.kind != OutputLine.Kind.STDERR }.take(MAX_INPUT_LINES).toList()
        for (f in filters) lines = applyOne(lines, f)
        return result.copy(lines = errors + lines)
    }

    internal fun applyOne(lines: List<OutputLine>, f: Filter): List<OutputLine> = when (f) {
        is Filter.Grep -> {
            val m = lines.filter { it.text.contains(f.pattern, f.ignoreCase) != f.invert }
            if (f.count) listOf(OutputLine(m.size.toString())) else m
        }
        is Filter.Head -> lines.take(f.n)
        is Filter.Tail -> lines.takeLast(f.n)
        is Filter.Wc -> {
            val l = lines.size
            val w = lines.sumOf { ln -> ln.text.split(WS).count { it.isNotEmpty() } }
            val c = lines.sumOf { it.text.length + 1 }
            listOf(OutputLine(when (f.mode) { 'l' -> "$l"; 'w' -> "$w"; 'c' -> "$c"; else -> "$l $w $c" }))
        }
        is Filter.Sort -> {
            val cmp: Comparator<OutputLine> = if (f.numeric) {
                compareBy<OutputLine> { NUM.find(it.text)?.value?.toDoubleOrNull() ?: Double.NEGATIVE_INFINITY }.thenBy { it.text }
            } else compareBy { it.text.lowercase(Locale.ROOT) }
            lines.sortedWith(if (f.reverse) cmp.reversed() else cmp)
        }
        is Filter.Uniq -> {
            val out = ArrayList<Pair<OutputLine, Int>>()
            for (ln in lines) {
                if (out.isNotEmpty() && out.last().first.text == ln.text) out[out.size - 1] = out.last().first to out.last().second + 1
                else out += ln to 1
            }
            out.map { (ln, n) -> if (f.count) ln.copy(text = "${n.toString().padStart(4)} ${ln.text}") else ln }
        }
        is Filter.Rev -> lines.map { it.copy(text = reverseText(it.text)) }
        is Filter.Tr -> lines.map { it.copy(text = translate(it.text, f)) }
    }

    private val WS = Regex("\\s+")
    private val NUM = Regex("-?\\d+(\\.\\d+)?")
}
