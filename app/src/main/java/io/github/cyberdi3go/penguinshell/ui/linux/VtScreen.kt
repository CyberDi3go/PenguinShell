/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

/**
 * rejilla VT mínima para la pantalla completa (`ESC[?1049h`): nano, less, htop.
 * Lógica pura (JVM), sin librerías. Entiende CUP/HVP, CUU/CUD/CUF/CUB, CHA, VPA, ED, EL, ECH,
 * ICH/DCH, IL/DL, SU/SD, DECSTBM (región de scroll), SGR básico (16 colores, 256 → los 16 primeros,
 * negrita, inverso), DECTCEM (cursor), DECCKM (flechas en modo aplicación), DECSC/DECRC, IND/RI/NEL.
 * OSC/DCS se ignoran. Guarda estado entre trozos.
 */
class VtScreen(cols: Int, rows: Int) {
    var cols = cols.coerceIn(MIN, MAX_COLS); private set
    var rows = rows.coerceIn(MIN, MAX_ROWS); private set

 /** Carácter y atributos de cada celda. Atributo: bits 0-4 fg (0 = por defecto, 1..16 = color+1), 5-9 bg, 10 negrita, 11 inverso. */
    private val lock = Any()

    private var chars = Array(this.rows) { CharArray(this.cols) { ' ' } }
    private var attrs = Array(this.rows) { IntArray(this.cols) }

    var cursorRow = 0; private set
    var cursorCol = 0; private set
    var cursorVisible = true; private set
 /** DECCKM: las flechas van como `ESC O A` en lugar de `ESC [ A`. */
    var appCursorKeys = false; private set

    private var attr = 0
    private var top = 0
    private var bottom = this.rows - 1
    private var wrapPending = false
    private var savedRow = 0
    private var savedCol = 0
    private var savedAttr = 0

 /**
 * líneas que salen por arriba se guardan aquí (hasta [historyLimit]; 0 = nada, como
 * hasta ahora en la pantalla completa de la pestaña 1). [historyDropped] cuenta las descartadas por el
 * principio, para que cada línea guardada tenga una clave estable.
 */
    var historyLimit = 0
    private val history = ArrayDeque<Pair<CharArray, IntArray>>()
    var historyDropped = 0L; private set
 /** pantalla alternativa (1049/1047/47) con [historyLimit] > 0: se guarda y restaura la principal. */
    private var altSaved: Triple<Array<CharArray>, Array<IntArray>, Pair<Int, Int>>? = null

    fun historySize(): Int = locked { history.size }
    fun historyRow(i: Int): Pair<CharArray, IntArray>? = locked { history.getOrNull(i)?.let { (c, a) -> c.copyOf() to a.copyOf() } }

    private enum class St { Normal, Esc, Csi, Str, StrEsc, Charset }
    private var st = St.Normal
    private val params = StringBuilder()

    fun charAt(r: Int, c: Int): Char = locked { chars[r][c] }
    fun attrAt(r: Int, c: Int): Int = locked { attrs[r][c] }
    fun rowText(r: Int): String = locked { String(chars[r]).trimEnd() }

 /** una sola exclusión entre el hilo que alimenta la rejilla y el que la pinta. */
    fun <T> locked(block: VtScreen.() -> T): T = synchronized(lock) { block() }

 /** una instantánea por fila con el tamaño real de la rejilla, bajo la misma exclusión. */
    fun <R> mapRows(f: (Int) -> R): List<R> = locked { (0 until this.rows).map(f) }


    fun resize(newCols: Int, newRows: Int) = locked {
        val c = newCols.coerceIn(MIN, MAX_COLS)
        val r = newRows.coerceIn(MIN, MAX_ROWS)
        if (c == cols && r == rows) return@locked
        val nc = Array(r) { CharArray(c) { ' ' } }
        val na = Array(r) { IntArray(c) }
 // si la rejilla encoge por debajo del cursor (se abre el teclado), las filas de
 // arriba pasan al scrollback y el cursor sigue a la vista, como en cualquier terminal.
        val shift = if (historyLimit > 0 && altSaved == null) (cursorRow - (r - 1)).coerceAtLeast(0) else 0
        for (y in 0 until shift) {
            history.addLast(chars[y].copyOf() to attrs[y].copyOf())
            while (history.size > historyLimit) { history.removeFirst(); historyDropped++ }
        }
        for (y in 0 until minOf(r, rows - shift)) for (x in 0 until minOf(c, cols)) {
            nc[y][x] = chars[y + shift][x]; na[y][x] = attrs[y + shift][x]
        }
        cursorRow -= shift
        chars = nc; attrs = na; cols = c; rows = r
        top = 0; bottom = r - 1
        cursorRow = cursorRow.coerceIn(0, r - 1); cursorCol = cursorCol.coerceIn(0, c - 1)
        wrapPending = false
    }

 /** Pantalla en blanco y estado inicial (al entrar en 1049). */
    fun reset() = locked {
        for (y in 0 until rows) { chars[y].fill(' '); attrs[y].fill(0) }
        cursorRow = 0; cursorCol = 0; attr = 0; top = 0; bottom = rows - 1
        wrapPending = false; cursorVisible = true; appCursorKeys = false; st = St.Normal; params.setLength(0)
    }

 /**
 * copia inmutable para pintar. La UI nunca lee la rejilla viva que el hilo del pty está
 * modificando (antes, un repintado por cualquier otro motivo podía ver un redibujado a medias).
 */
    fun snapshot(): VtScreen = locked {
        val c = VtScreen(cols, rows)
        c.chars = Array(rows) { chars[it].copyOf() }
        c.attrs = Array(rows) { attrs[it].copyOf() }
        c.cursorRow = cursorRow; c.cursorCol = cursorCol
        c.cursorVisible = cursorVisible; c.appCursorKeys = appCursorKeys
        c
    }

 /** toda la rejilla son espacios (borrado antes de redibujar). */
    fun isBlank(): Boolean = locked { chars.all { row -> row.all { it == ' ' } } }

 /** último CSI procesado (solo la secuencia, sin texto) para el registro de fallos. */
    @Volatile var lastCsi: String = ""
        private set

    fun feed(text: String) = locked {
        for (ch in text) step(ch)
    }

    private fun step(ch: Char) {
        when (st) {
            St.Normal -> normal(ch)
            St.Esc -> esc(ch)
            St.Csi -> when {
                ch.code in 0x40..0x7E -> { st = St.Normal; csi(ch) }
                ch.code in 0x20..0x3F -> if (params.length < 64) params.append(ch)
                ch == ESC -> st = St.Esc
                else -> st = St.Normal
            }
            St.Str -> when (ch) { BEL, '\u009C' -> st = St.Normal; ESC -> st = St.StrEsc; else -> Unit }
            St.StrEsc -> st = if (ch == '\\') St.Normal else St.Str
            St.Charset -> st = St.Normal
        }
    }

    private fun normal(ch: Char) {
        when {
            ch == ESC -> st = St.Esc
            ch == '\u009B' -> { params.setLength(0); st = St.Csi }
            ch == '\r' -> { cursorCol = 0; wrapPending = false }
            ch == '\n' || ch == '\u000B' || ch == '\u000C' -> lineFeed()
            ch == '\b' -> { if (cursorCol > 0) cursorCol--; wrapPending = false }
            ch == '\t' -> { cursorCol = minOf((cursorCol / 8 + 1) * 8, cols - 1); wrapPending = false }
            ch.code < 0x20 || ch.code == 0x7F || ch.code in 0x80..0x9F -> Unit
            else -> put(ch)
        }
    }

    private fun esc(ch: Char) {
        st = St.Normal
        when (ch) {
            '[' -> { params.setLength(0); st = St.Csi }
            ']', 'P', 'X', '^', '_' -> st = St.Str
            '(', ')', '*', '+' -> st = St.Charset
            '7' -> { savedRow = cursorRow; savedCol = cursorCol; savedAttr = attr }
            '8' -> { cursorRow = savedRow.coerceIn(0, rows - 1); cursorCol = savedCol.coerceIn(0, cols - 1); attr = savedAttr; wrapPending = false }
            'D' -> lineFeed()
            'E' -> { cursorCol = 0; lineFeed() }
            'M' -> reverseIndex()
            'c' -> reset()
            else -> Unit
        }
    }

    private fun put(ch: Char) {
        if (wrapPending) { cursorCol = 0; lineFeed(); wrapPending = false }
        chars[cursorRow][cursorCol] = ch
        attrs[cursorRow][cursorCol] = attr
        if (cursorCol == cols - 1) wrapPending = true else cursorCol++
    }

    private fun lineFeed() {
        wrapPending = false
        if (cursorRow == bottom) scrollUp(1) else if (cursorRow < rows - 1) cursorRow++
    }

    private fun reverseIndex() {
        wrapPending = false
        if (cursorRow == top) scrollDown(1) else if (cursorRow > 0) cursorRow--
    }

    private fun scrollUp(n: Int) {
        repeat(n.coerceAtMost(bottom - top + 1)) {
            val c = chars[top]; val a = attrs[top]
            if (historyLimit > 0 && top == 0 && altSaved == null) {
                history.addLast(c.copyOf() to a.copyOf())
                while (history.size > historyLimit) { history.removeFirst(); historyDropped++ }
            }
            for (y in top until bottom) { chars[y] = chars[y + 1]; attrs[y] = attrs[y + 1] }
            c.fill(' '); a.fill(bgOnly()); chars[bottom] = c; attrs[bottom] = a
        }
    }

    private fun scrollDown(n: Int) {
        repeat(n.coerceAtMost(bottom - top + 1)) {
            val c = chars[bottom]; val a = attrs[bottom]
            for (y in bottom downTo top + 1) { chars[y] = chars[y - 1]; attrs[y] = attrs[y - 1] }
            c.fill(' '); a.fill(bgOnly()); chars[top] = c; attrs[top] = a
        }
    }

 /** Lo que queda en una celda borrada: solo el fondo actual (como xterm). */
    private fun bgOnly() = attr and (BG_MASK)

    private fun clear(r: Int, from: Int, to: Int) {
        for (x in from.coerceAtLeast(0) until to.coerceAtMost(cols)) { chars[r][x] = ' '; attrs[r][x] = bgOnly() }
    }

    private fun csi(final: Char) {
        val raw = params.toString()
        lastCsi = raw + final
        val private = raw.startsWith("?")
 // parámetros acotados a 0..9999 (un `ESC[-5A` o un número enorme ya no sacan el cursor de rango).
        val list = (if (private) raw.substring(1) else raw).split(';').map { (it.toIntOrNull() ?: 0).coerceIn(0, 9999) }
        fun p(i: Int, def: Int = 1) = list.getOrNull(i)?.takeIf { it != 0 } ?: def
        if (private) {
            if (final == 'h' || final == 'l') {
                val on = final == 'h'
                for (m in list) when (m) {
                    25 -> cursorVisible = on
                    1 -> appCursorKeys = on
                    1049, 1047, 47 -> if (historyLimit > 0) altScreen(on)
                }
            }
            return
        }
        wrapPending = false
        when (final) {
            'A' -> cursorRow = (cursorRow - p(0)).coerceAtLeast(if (cursorRow >= top) top else 0)
            'B' -> cursorRow = (cursorRow + p(0)).coerceAtMost(if (cursorRow <= bottom) bottom else rows - 1)
            'C' -> cursorCol = (cursorCol + p(0)).coerceAtMost(cols - 1)
            'D' -> cursorCol = (cursorCol - p(0)).coerceAtLeast(0)
            'E' -> { cursorRow = (cursorRow + p(0)).coerceAtMost(rows - 1); cursorCol = 0 }
            'F' -> { cursorRow = (cursorRow - p(0)).coerceAtLeast(0); cursorCol = 0 }
            'G', '`' -> cursorCol = (p(0) - 1).coerceIn(0, cols - 1)
            'd' -> cursorRow = (p(0) - 1).coerceIn(0, rows - 1)
            'H', 'f' -> { cursorRow = (p(0) - 1).coerceIn(0, rows - 1); cursorCol = (p(1) - 1).coerceIn(0, cols - 1) }
            'J' -> when (list.getOrNull(0) ?: 0) {
                0 -> { clear(cursorRow, cursorCol, cols); for (y in cursorRow + 1 until rows) clear(y, 0, cols) }
                1 -> { for (y in 0 until cursorRow) clear(y, 0, cols); clear(cursorRow, 0, cursorCol + 1) }
                2 -> for (y in 0 until rows) clear(y, 0, cols)
                else -> Unit // 3 = borrar el scrollback: no toca la pantalla visible (como xterm)
            }
            'K' -> when (list.getOrNull(0) ?: 0) {
                0 -> clear(cursorRow, cursorCol, cols)
                1 -> clear(cursorRow, 0, cursorCol + 1)
                else -> clear(cursorRow, 0, cols)
            }
            'X' -> clear(cursorRow, cursorCol, cursorCol + p(0))
            '@' -> {
                val n = p(0).coerceAtMost(cols - cursorCol)
                val r = chars[cursorRow]; val a = attrs[cursorRow]
                for (x in cols - 1 downTo cursorCol + n) { r[x] = r[x - n]; a[x] = a[x - n] }
                clear(cursorRow, cursorCol, cursorCol + n)
            }
            'P' -> {
                val n = p(0).coerceAtMost(cols - cursorCol)
                val r = chars[cursorRow]; val a = attrs[cursorRow]
                for (x in cursorCol until cols - n) { r[x] = r[x + n]; a[x] = a[x + n] }
                clear(cursorRow, cols - n, cols)
            }
            'L' -> if (cursorRow in top..bottom) { val t = top; top = cursorRow; scrollDown(p(0)); top = t }
            'M' -> if (cursorRow in top..bottom) { val t = top; top = cursorRow; scrollUp(p(0)); top = t }
            'S' -> scrollUp(p(0))
            'T' -> scrollDown(p(0))
            'r' -> {
                val t = (p(0) - 1).coerceIn(0, rows - 1)
                val b = (p(1, rows) - 1).coerceIn(0, rows - 1)
                if (t < b) { top = t; bottom = b } else { top = 0; bottom = rows - 1 }
                cursorRow = 0; cursorCol = 0
            }
            's' -> { savedRow = cursorRow; savedCol = cursorCol; savedAttr = attr }
            'u' -> { cursorRow = savedRow.coerceIn(0, rows - 1); cursorCol = savedCol.coerceIn(0, cols - 1); attr = savedAttr }
            'm' -> sgr(if (raw.isEmpty()) listOf(0) else list)
            else -> Unit
        }
    }

    private fun sgr(list: List<Int>) {
        var i = 0
        while (i < list.size) {
            when (val n = list[i]) {
                0 -> attr = 0
                1 -> attr = attr or BOLD
                22 -> attr = attr and BOLD.inv()
                7 -> attr = attr or INVERSE
                27 -> attr = attr and INVERSE.inv()
                in 30..37 -> attr = setFg(n - 30 + 1)
                39 -> attr = setFg(0)
                in 40..47 -> attr = setBg(n - 40 + 1)
                49 -> attr = setBg(0)
                in 90..97 -> attr = setFg(n - 90 + 9)
                in 100..107 -> attr = setBg(n - 100 + 9)
                38, 48 -> {
 // 38;5;n / 48;5;n: solo los 16 primeros; 38;2;r;g;b se salta.
                    val mode = list.getOrNull(i + 1)
                    if (mode == 5) {
                        val idx = list.getOrNull(i + 2) ?: 0
                        val v = if (idx in 0..15) idx + 1 else 0
                        attr = if (n == 38) setFg(v) else setBg(v)
                        i += 2
                    } else if (mode == 2) {
                        i += 4
                    }
                }
            }
            i++
        }
    }

    private fun altScreen(on: Boolean) {
        if (on && altSaved == null) {
            altSaved = Triple(Array(rows) { chars[it].copyOf() }, Array(rows) { attrs[it].copyOf() }, cursorRow to cursorCol)
            for (y in 0 until rows) { chars[y].fill(' '); attrs[y].fill(0) }
            cursorRow = 0; cursorCol = 0
        } else if (!on) {
            val saved = altSaved ?: return
            altSaved = null
            for (y in 0 until rows) {
                chars[y].fill(' '); attrs[y].fill(0)
                val sc = saved.first.getOrNull(y) ?: continue; val sa = saved.second[y]
                for (x in 0 until minOf(cols, sc.size)) { chars[y][x] = sc[x]; attrs[y][x] = sa[x] }
            }
            cursorRow = saved.third.first.coerceIn(0, rows - 1); cursorCol = saved.third.second.coerceIn(0, cols - 1)
        }
        top = 0; bottom = rows - 1; wrapPending = false
    }

    private fun setFg(v: Int) = (attr and FG_MASK.inv()) or (v and 0x1F)
    private fun setBg(v: Int) = (attr and BG_MASK.inv()) or ((v and 0x1F) shl 5)

    companion object {
        const val ESC = '\u001B'
        const val BEL = '\u0007'
        const val MIN = 2
        const val MAX_COLS = 400
        const val MAX_ROWS = 200
        const val FG_MASK = 0x1F
        const val BG_MASK = 0x1F shl 5
        const val BOLD = 1 shl 10
        const val INVERSE = 1 shl 11

 /** Color de primer plano: 0 = por defecto, 1..16 = índice ANSI + 1. */
        fun fg(a: Int) = a and FG_MASK
        fun bg(a: Int) = (a and BG_MASK) shr 5
        fun bold(a: Int) = a and BOLD != 0
        fun inverse(a: Int) = a and INVERSE != 0
    }
}

/**
 * separa la salida cruda del pty en tramos de vista normal y de pantalla
 * completa (`ESC[?1049h` / `?1049l`, también 1047 y 47). Una marca partida entre trozos se espera
 * al siguiente. Lógica pura.
 */
class AltScreenSplitter {
    sealed class Part {
        data class Normal(val text: String) : Part()
        data class Alt(val text: String) : Part()
        data object Enter : Part()
        data object Exit : Part()
    }

    var inAlt = false
        private set
    private var carry = ""

    fun feed(chunk: String): List<Part> {
        val text = carry + chunk
        carry = ""
        val out = ArrayList<Part>(2)
        var i = 0
        var segStart = 0
        while (i < text.length) {
            if (text[i] != '\u001B') { i++; continue }
            val markers = if (inAlt) EXIT else ENTER
            val hit = markers.firstOrNull { text.startsWith(it, i) }
            if (hit != null) {
                emit(out, text.substring(segStart, i))
                inAlt = !inAlt
                out += if (inAlt) Part.Enter else Part.Exit
                i += hit.length
                segStart = i
                continue
            }
 // ¿Prefijo de una marca al final del trozo? Se guarda para el siguiente.
            val rest = text.substring(i)
            if (rest.length < LONGEST && markers.any { it.startsWith(rest) }) {
                emit(out, text.substring(segStart, i))
                carry = rest
                return out
            }
            i++
        }
        emit(out, text.substring(segStart))
        return out
    }

    private fun emit(out: MutableList<Part>, s: String) {
        if (s.isEmpty()) return
        out += if (inAlt) Part.Alt(s) else Part.Normal(s)
    }

    companion object {
        private val ENTER = listOf("\u001B[?1049h", "\u001B[?1047h", "\u001B[?47h")
        private val EXIT = listOf("\u001B[?1049l", "\u001B[?1047l", "\u001B[?47l")
        private const val LONGEST = 8

        private val ESCAPES = Regex("\u001B(\\[[\\x20-\\x3F]*[\\x40-\\x7E]|\\][^\\u0007\\u001B]*(\\u0007|\\u001B\\\\)?|[\\x20-\\x2F]*[\\x30-\\x7E])")

 /** ¿hay algo visible (no solo secuencias de escape, `\r` o controles)? */
        fun hasVisibleText(s: CharSequence): Boolean =
            ESCAPES.replace(s, "").any { it == '\n' || (it.code >= 0x20 && it.code != 0x7F) }
    }
}
