/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

/**
 * Rejilla VT para la pantalla completa (`ESC[?1049h`) de nano, less o htop.
 * Lógica pura (JVM), sin librerías. Entiende CUP/HVP, CUU/CUD/CUF/CUB, CHA, VPA, ED, EL, ECH,
 * ICH/DCH, IL/DL, SU/SD, DECSTBM (región de scroll), SGR básico (16 colores, 256 → los 16 primeros,
 * negrita, inverso), DECTCEM (cursor), DECCKM (flechas en modo aplicación), DECSC/DECRC, IND/RI/NEL.
 * OSC/DCS se ignoran. Guarda estado entre trozos.
 */
class VtScreen private constructor(cols: Int, rows: Int, source: VtScreen?) {
    constructor(cols: Int, rows: Int) : this(cols, rows, null)

    var cols = cols.coerceIn(MIN, MAX_COLS); private set
    var rows = rows.coerceIn(MIN, MAX_ROWS); private set

    private val lock = Any()

    // snapshot() mantiene el bloqueo de la rejilla original durante la construcción.
    // Copiar cada fila directamente evita crear y descartar una segunda rejilla en blanco.
    private var chars: Array<CharArray> = Array(this.rows) { y ->
        source?.chars?.get(y)?.copyOf() ?: CharArray(this.cols) { ' ' }
    }

    /** Bits 0-4 de primer plano (0 por defecto, 1..16 para color), 5-9 de fondo, 10 negrita y 11 inverso. */
    private var attrs: Array<IntArray> = Array(this.rows) { y ->
        source?.attrs?.get(y)?.copyOf() ?: IntArray(this.cols)
    }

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

    /** Máximo de líneas anteriores en las pestañas adicionales. La principal usa cero. */
    var historyLimit = 0
    private val history = ArrayDeque<Pair<CharArray, IntArray>>()
    var historyDropped = 0L; private set

    /** La pantalla alternativa (1049/1047/47) guarda y restaura la principal si hay historial. */
    private var altSaved: Triple<Array<CharArray>, Array<IntArray>, Pair<Int, Int>>? = null

    fun historySize(): Int = locked { history.size }
    fun historyRow(i: Int): Pair<CharArray, IntArray>? = locked {
        history.getOrNull(i)?.let { (c, a) -> c.copyOf() to a.copyOf() }
    }

    /**
     * La fila archivada ya es una copia y nunca vuelve a escribirse. Una captura fija su
     * posición incluso si después sale de la cola. Solo se copian las celdas que pide la UI.
     * El índice absoluto [firstId] + posición identifica la misma fila al desplazar la lista.
     */
    internal class HistorySnapshot(
        val firstId: Long,
        private val rows: List<Pair<CharArray, IntArray>>,
    ) {
        val size: Int get() = rows.size

        fun copyRow(index: Int): Pair<CharArray, IntArray> {
            val (text, styles) = rows[index]
            return text.copyOf() to styles.copyOf()
        }

        fun rowText(index: Int): String = String(rows[index].first).trimEnd()
    }

    internal fun historySnapshot(): HistorySnapshot = locked {
        HistorySnapshot(historyDropped, history.toList())
    }

    internal fun copyRow(row: Int): Pair<CharArray, IntArray> = locked {
        chars[row].copyOf() to attrs[row].copyOf()
    }

    /** Copiar al archivar permite reciclar inmediatamente las matrices de la rejilla visible. */
    private fun archiveRow(row: Int) {
        history.addLast(chars[row].copyOf() to attrs[row].copyOf())
        while (history.size > historyLimit) {
            history.removeFirst()
            historyDropped++
        }
    }

    private enum class St { Normal, Esc, Csi, Str, StrEsc, Charset }
    private var st = St.Normal
    private val params = StringBuilder()
    private val arguments = CsiParameters()

    fun charAt(r: Int, c: Int): Char = locked { chars[r][c] }
    fun attrAt(r: Int, c: Int): Int = locked { attrs[r][c] }
    fun rowText(r: Int): String = locked { String(chars[r]).trimEnd() }

    /** El lector de la UI y el escritor del pty comparten el mismo bloqueo. */
    fun <T> locked(block: VtScreen.() -> T): T = synchronized(lock) { block() }

    /** Lee todas las filas con el tamaño real de la rejilla bajo el mismo bloqueo. */
    fun <R> mapRows(f: (Int) -> R): List<R> = locked { (0 until this.rows).map(f) }

    /**
     * Entrega texto y atributos por tramos con un solo bloqueo por fila. El cursor se dibuja
     * en vídeo inverso y por eso siempre ocupa un tramo propio, incluso entre dos espacios.
     * Las matrices mutables nunca salen de la rejilla.
     */
    internal fun forEachRun(row: Int, emit: (String, Int, Boolean) -> Unit) = locked {
        val cursor = if (cursorVisible && row == cursorRow) cursorCol else -1
        val attributes = attrs[row]
        var start = 0
        while (start < cols) {
            val style = attributes[start]
            var end = start + 1
            if (start != cursor) {
                while (end < cols && end != cursor && attributes[end] == style) end++
            }
            emit(String(chars[row], start, end - start), style, start == cursor)
            start = end
        }
    }

    fun resize(newCols: Int, newRows: Int) = locked {
        val c = newCols.coerceIn(MIN, MAX_COLS)
        val r = newRows.coerceIn(MIN, MAX_ROWS)
        if (c == cols && r == rows) return@locked
        val nc = Array(r) { CharArray(c) { ' ' } }
        val na = Array(r) { IntArray(c) }
        // Si el teclado reduce el espacio, las filas superiores pasan al historial
        // y el cursor sigue dentro de la pantalla visible.
        val shift = if (historyLimit > 0 && altSaved == null) (cursorRow - (r - 1)).coerceAtLeast(0) else 0
        for (y in 0 until shift) archiveRow(y)
        val width = minOf(c, cols)
        for (y in 0 until minOf(r, rows - shift)) {
            chars[y + shift].copyInto(nc[y], endIndex = width)
            attrs[y + shift].copyInto(na[y], endIndex = width)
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

    /** Copia independiente de la pantalla visible. El hilo del pty puede seguir escribiendo. */
    fun snapshot(): VtScreen = locked {
        val c = VtScreen(cols, rows, this)
        c.cursorRow = cursorRow; c.cursorCol = cursorCol
        c.cursorVisible = cursorVisible; c.appCursorKeys = appCursorKeys
        c
    }

    /** Toda la rejilla son espacios (borrado antes de redibujar). */
    fun isBlank(): Boolean = locked { chars.all { row -> row.all { it == ' ' } } }

    /** Último CSI procesado (solo la secuencia, sin texto) para el registro de fallos. */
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
                ch.code in 0x20..0x3F -> if (params.length < CsiParameters.MAX_CHARS) params.append(ch)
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
            if (historyLimit > 0 && top == 0 && altSaved == null) archiveRow(top)
            chars.copyInto(chars, top, top + 1, bottom + 1)
            attrs.copyInto(attrs, top, top + 1, bottom + 1)
            c.fill(' '); a.fill(bgOnly()); chars[bottom] = c; attrs[bottom] = a
        }
    }

    private fun scrollDown(n: Int) {
        repeat(n.coerceAtMost(bottom - top + 1)) {
            val c = chars[bottom]; val a = attrs[bottom]
            chars.copyInto(chars, top + 1, top, bottom)
            attrs.copyInto(attrs, top + 1, top, bottom)
            c.fill(' '); a.fill(bgOnly()); chars[top] = c; attrs[top] = a
        }
    }

    /** Lo que queda en una celda borrada: solo el fondo actual (como xterm). */
    private fun bgOnly() = attr and (BG_MASK)

    private fun clear(r: Int, from: Int, to: Int) {
        for (x in from.coerceAtLeast(0) until to.coerceAtMost(cols)) { chars[r][x] = ' '; attrs[r][x] = bgOnly() }
    }

    private fun csi(final: Char) {
        val privateMode = params.firstOrNull() == '?'
        arguments.parse(params, if (privateMode) 1 else 0)
        // El siguiente CSI vacía params al empezar. Esta es la única copia para el diagnóstico.
        lastCsi = params.append(final).toString()
        fun p(i: Int, def: Int = 1): Int {
            val value = arguments[i]
            return if (value == 0) def else value
        }
        if (privateMode) {
            if (final == 'h' || final == 'l') {
                val on = final == 'h'
                for (i in 0 until arguments.size) when (arguments[i]) {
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
            'J' -> when (arguments[0]) {
                0 -> { clear(cursorRow, cursorCol, cols); for (y in cursorRow + 1 until rows) clear(y, 0, cols) }
                1 -> { for (y in 0 until cursorRow) clear(y, 0, cols); clear(cursorRow, 0, cursorCol + 1) }
                2 -> for (y in 0 until rows) clear(y, 0, cols)
                else -> Unit // 3 = borrar el scrollback: no toca la pantalla visible (como xterm)
            }
            'K' -> when (arguments[0]) {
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
            'm' -> sgr()
            else -> Unit
        }
    }

    private fun sgr() {
        var i = 0
        while (i < arguments.size) {
            when (val n = arguments[i]) {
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
                    // 38;5;n y 48;5;n se limitan a 16 colores. Se omite la variante RGB.
                    val mode = arguments[i + 1]
                    if (mode == 5) {
                        val idx = arguments[i + 2]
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
