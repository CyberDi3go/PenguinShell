/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

/**
 * Rejilla VT para la pantalla completa (`ESC[?1049h`) de nano, less o htop.
 * Lógica pura (JVM), sin librerías. Entiende CUP/HVP, CUU/CUD/CUF/CUB, CHA, VPA, ED, EL, ECH,
 * ICH/DCH, IL/DL, SU/SD, REP, CHT/CBT, DECSTBM (región de scroll), SGR (256 colores, el color real se
 * acerca al más parecido; negrita, tenue, cursiva, subrayado, inverso), DECTCEM (cursor), DECCKM (flechas
 * en modo aplicación), DECAWM (ajuste de línea), DECSC/DECRC, IND/RI/NEL y el juego de líneas del VT100.
 * OSC/DCS y las órdenes con prefijo `<`, `=` o `>` se ignoran. Guarda estado entre trozos.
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

    /** Bits 0-8 de primer plano (0 por defecto, 1..256 para color), 9-17 de fondo y después los estilos. */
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
    private var autoWrap = true

    /** Último carácter escrito, para REP. ncurses lo usa en las barras y líneas de caracteres iguales. */
    private var lastChar = ' '

    /** G0 y G1 con el juego de líneas del VT100, cuál está en uso y cuál se está eligiendo. */
    private val drawing = BooleanArray(2)
    private var charset = 0
    private var choosing = -1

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
        autoWrap = true; drawing.fill(false); charset = 0; lastChar = ' '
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
            St.Charset -> { st = St.Normal; if (choosing >= 0) drawing[choosing] = ch == '0' }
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
            ch == '\u000E' -> charset = 1
            ch == '\u000F' -> charset = 0
            ch.code < 0x20 || ch.code == 0x7F || ch.code in 0x80..0x9F -> Unit
            ch.code >= 0x300 && zeroWidth(ch) -> combine(ch)
            else -> put(if (drawing[charset] && ch in '`'..'~') LINES[ch - '`'] else ch)
        }
    }

    private fun esc(ch: Char) {
        st = St.Normal
        when (ch) {
            '[' -> { params.setLength(0); st = St.Csi }
            ']', 'P', 'X', '^', '_' -> st = St.Str
            in ' '..'/' -> { choosing = "()".indexOf(ch); st = St.Charset } // ESC ( B, ESC # 8, ESC % G…
            '7' -> { savedRow = cursorRow; savedCol = cursorCol; savedAttr = attr }
            '8' -> { cursorRow = savedRow.coerceIn(0, rows - 1); cursorCol = savedCol.coerceIn(0, cols - 1); attr = savedAttr; wrapPending = false }
            'D' -> lineFeed()
            'E' -> { cursorCol = 0; lineFeed() }
            'M' -> reverseIndex()
            'c' -> reset()
            else -> Unit
        }
    }

    private fun zeroWidth(ch: Char): Boolean = when (Character.getType(ch).toByte()) {
        Character.NON_SPACING_MARK, Character.ENCLOSING_MARK, Character.FORMAT -> true
        else -> false
    }

    /** Un acento suelto se une a la letra anterior si existe la letra acentuada. Nunca ocupa una celda. */
    private fun combine(mark: Char) {
        val col = if (wrapPending) cursorCol else cursorCol - 1
        if (col < 0) return
        val joined = java.text.Normalizer.normalize("${chars[cursorRow][col]}$mark", java.text.Normalizer.Form.NFC)
        if (joined.length == 1) chars[cursorRow][col] = joined[0]
    }

    private fun put(ch: Char) {
        lastChar = ch
        if (wrapPending) { cursorCol = 0; lineFeed(); wrapPending = false }
        chars[cursorRow][cursorCol] = ch
        attrs[cursorRow][cursorCol] = attr
        if (cursorCol == cols - 1) wrapPending = autoWrap else cursorCol++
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
        // `CSI > 1 u` or `CSI > 4 ; 2 m` configure the keyboard of other terminals. Read as `u` or `m`
        // they moved the cursor and lost the colors.
        if (params.first().let { it in '<'..'>' } || params.any { it in ' '..'/' }) return
        if (privateMode) {
            if (final == 'h' || final == 'l') {
                val on = final == 'h'
                for (i in 0 until arguments.size) when (arguments[i]) {
                    25 -> cursorVisible = on
                    1 -> appCursorKeys = on
                    7 -> { autoWrap = on; if (!on) wrapPending = false }
                    1049, 1047, 47 -> if (historyLimit > 0) altScreen(on)
                }
            }
            return
        }
        if (final == 'm') return sgr()
        if (final == 'b') return repeat(p(0).coerceAtMost(cols * rows)) { put(lastChar) }
        wrapPending = false
        when (final) {
            'A' -> cursorRow = (cursorRow - p(0)).coerceAtLeast(if (cursorRow >= top) top else 0)
            'B', 'e' -> cursorRow = (cursorRow + p(0)).coerceAtMost(if (cursorRow <= bottom) bottom else rows - 1)
            'C', 'a' -> cursorCol = (cursorCol + p(0)).coerceAtMost(cols - 1)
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
            'I' -> cursorCol = minOf((cursorCol / 8 + p(0)) * 8, cols - 1)
            'Z' -> cursorCol = (((cursorCol + 7) / 8 - p(0)) * 8).coerceAtLeast(0)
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
            else -> Unit
        }
    }

    private fun sgr() {
        var i = 0
        while (i < arguments.size) {
            // `4:3` or `38:2::r:g:b`: what follows a colon belongs to the code before it.
            var parts = 0
            while (arguments.follows(i + 1 + parts)) parts++
            var used = 0
            when (val n = arguments[i]) {
                0 -> attr = 0
                1 -> attr = attr or BOLD
                2 -> attr = attr or DIM
                3 -> attr = attr or ITALIC
                4 -> attr = if (parts > 0 && arguments[i + 1] == 0) attr and UNDERLINE.inv() else attr or UNDERLINE
                21 -> attr = attr or UNDERLINE
                22 -> attr = attr and (BOLD or DIM).inv()
                23 -> attr = attr and ITALIC.inv()
                24 -> attr = attr and UNDERLINE.inv()
                7 -> attr = attr or INVERSE
                27 -> attr = attr and INVERSE.inv()
                in 30..37 -> attr = setFg(n - 30 + 1)
                39 -> attr = setFg(0)
                in 40..47 -> attr = setBg(n - 40 + 1)
                49 -> attr = setBg(0)
                in 90..97 -> attr = setFg(n - 90 + 9)
                in 100..107 -> attr = setBg(n - 100 + 9)
                38, 48 -> {
                    var color = -1
                    when (arguments[i + 1]) {
                        5 -> { color = arguments[i + 2].takeIf { it in 0..255 } ?: -1; used = 2 }
                        2 -> {
                            val at = if (parts >= 5) i + 3 else i + 2
                            color = nearest(arguments[at], arguments[at + 1], arguments[at + 2])
                            used = 4
                        }
                    }
                    attr = if (n == 38) setFg(color + 1) else setBg(color + 1)
                }
            }
            i += 1 + if (parts > 0) parts else used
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

    private fun setFg(v: Int) = (attr and FG_MASK.inv()) or (v and COLOR)
    private fun setBg(v: Int) = (attr and BG_MASK.inv()) or ((v and COLOR) shl BG_SHIFT)

    companion object {
        const val ESC = '\u001B'
        const val BEL = '\u0007'
        const val MIN = 2
        const val MAX_COLS = 400
        const val MAX_ROWS = 200
        private const val COLOR = 0x1FF
        private const val BG_SHIFT = 9
        const val FG_MASK = COLOR
        const val BG_MASK = COLOR shl BG_SHIFT
        const val BOLD = 1 shl 18
        const val INVERSE = 1 shl 19
        const val DIM = 1 shl 20
        const val UNDERLINE = 1 shl 21
        const val ITALIC = 1 shl 22

        /** Juego de líneas del VT100, de «`» a «~». */
        internal const val LINES = "◆▒␉␌␍␊°±␤␋┘┐┌└┼⎺⎻─⎼⎽├┤┴┬│≤≥π≠£·"

        /** El color de la paleta de 256 más parecido (cubo de 6×6×6 o escala de grises). */
        internal fun nearest(red: Int, green: Int, blue: Int): Int {
            val r = red.coerceIn(0, 255); val g = green.coerceIn(0, 255); val b = blue.coerceIn(0, 255)
            fun step(v: Int) = if (v < 48) 0 else if (v < 115) 1 else (v - 35) / 40
            fun level(s: Int) = if (s == 0) 0 else 55 + s * 40
            fun far(x: Int, y: Int, z: Int) = (x - r) * (x - r) + (y - g) * (y - g) + (z - b) * (z - b)
            val cr = step(r); val cg = step(g); val cb = step(b)
            val shade = (((r + g + b) / 3 - 3) / 10).coerceIn(0, 23)
            val gray = 8 + shade * 10
            return if (far(gray, gray, gray) < far(level(cr), level(cg), level(cb))) 232 + shade
            else 16 + 36 * cr + 6 * cg + cb
        }

        /** Color de primer plano: 0 = por defecto, 1..256 = índice de la paleta + 1. */
        fun fg(a: Int) = a and FG_MASK
        fun bg(a: Int) = (a and BG_MASK) shr BG_SHIFT
        fun bold(a: Int) = a and BOLD != 0
        fun inverse(a: Int) = a and INVERSE != 0
    }
}
