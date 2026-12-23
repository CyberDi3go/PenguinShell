/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

/**
 * Filtra la salida ANSI/VT del pty. Conserva el estado entre llamadas a [feed] para reconocer
 * una secuencia incluso cuando sus caracteres llegan en varias lecturas.
 *
 * Se quitan CSI (`ESC [ … final`), OSC/DCS/SOS/PM/APC (hasta BEL o `ESC \`), selección de juego
 * de caracteres (`ESC ( B`…), secuencias ESC sueltas (`ESC 7`, `ESC =`, `ESC # 8`…), C1 de 8 bits
 * y los controles C0 salvo `\n`, `\r`, `\b` y `\t`, que se dejan para [SessionLineAssembler].
 *
 * Con [markers] = true, «borrar hasta el final de la línea» (CSI K / 0K) sale como [ERASE_EOL] y
 * «borrar la pantalla» (CSI 2J / 3J) como [CLEAR_SCREEN], para que el ensamblador los aplique.
 *
 * Con [onOsc], el contenido de cada OSC (`ESC ]` o 0x9D, hasta BEL, ST o `ESC \`)
 * se entrega entero aunque llegue partido entre trozos (p. ej. OSC 7 con el directorio actual).
 * Nunca sale en el texto. Un OSC de más de [MAX_OSC] caracteres se descarta.
 */
class AnsiStripper(
    private val markers: Boolean = false,
    /**
     * Barra de estado tipo apt (`ESC 7`, `ESC [ fila ; col H|f`, texto, `ESC 8`). Ese
     * texto se pinta en una fila fija abajo, no en el flujo: aquí sale por [onStatus] y nunca se
     * mezcla con la salida. La región de desplazamiento (`ESC [ a ; b r`, `ESC [ r`) no afecta al
     * flujo por líneas. Solo con [markers] = true.
     */
    private val onStatus: ((String) -> Unit)? = null,
    // onOsc sigue siendo el último parámetro: `AnsiStripper(markers = true) { osc -> … }`.
    private val onOsc: ((String) -> Unit)? = null,
) {

    private enum class State { Normal, Esc, Csi, Str, StrEsc, Charset, EscIntermediate }

    private var state = State.Normal
    private val params = StringBuilder()
    private val osc = StringBuilder()
    /** true mientras se guarda el contenido de un OSC (y no se ha pasado de [MAX_OSC]). */
    private var capturing = false
    /** cursor guardado (`ESC 7` / `CSI s`) y, tras un salto absoluto, texto de la barra de estado. */
    private var saved = false
    private var diverting = false
    private val status = StringBuilder()
    /**
     * apt prepara su barra con `\n ESC7 ESC[0;Nr ESC8 ESC[1A`: ese `\n` suelto deja una línea en blanco que
     * el terminal real vuelve a pisar con la subida de cursor. Un `\n` que sigue a otro `\n` (línea en blanco real
     * o la de apt) se retiene hasta ver qué viene: si es «región + subir 1», se descarta; si sale cualquier otra cosa,
     * se emite en su sitio (nunca se pierde salida).
     */
    private var heldNl = false
    private var regionSet = false
    private var lastNl = false

    fun feed(chunk: String): String {
        val out = StringBuilder(chunk.length)
        for (c in chunk) {
            val before = out.length
            step(c, out)
            if (heldNl && out.length > before) { out.insert(before, '\n'); heldNl = false }
            if (out.isNotEmpty() && out.length > before) lastNl = out[out.length - 1] == '\n'
        }
        return out.toString()
    }

    /** Olvida una secuencia a medias (p. ej. al terminar la sesión). */
    fun reset() {
        state = State.Normal
        params.setLength(0)
        osc.setLength(0)
        capturing = false
        saved = false
        heldNl = false; regionSet = false; lastNl = false
        endDivert(null)
    }

    /**
     * Si se supera el límite o llega un salto de línea, [out] recupera todo el texto
     * retenido. En caso de restauración del cursor, se entrega la barra a [onStatus].
     */
    private fun endDivert(out: StringBuilder?) {
        if (!diverting) return
        diverting = false
        if (out != null) out.append(status) else onStatus?.invoke(status.toString().trim())
        status.setLength(0)
    }

    private fun step(c: Char, out: StringBuilder) {
        when (state) {
            State.Normal -> normal(c, out)
            State.Esc -> when (c) {
                '[' -> { params.setLength(0); state = State.Csi }
                ']' -> startStr(capture = true)
                'P', 'X', '^', '_' -> startStr(capture = false)
                '(', ')', '*', '+', '-', '.', '/' -> state = State.Charset
                ESC -> state = State.Esc
                else -> when {
                    c.code in 0x20..0x2F -> state = State.EscIntermediate
                    c == '7' && markers -> { state = State.Normal; saved = true }
                    c == '8' && markers -> { state = State.Normal; saved = false; endDivert(null) }
                    c == 'c' && markers -> { state = State.Normal; saved = false; endDivert(null) } // RIS
                    c.code in 0x30..0x7E -> state = State.Normal // ESC =, ESC M…
                    else -> { state = State.Normal; normal(c, out) } // control: se aborta el ESC
                }
            }
            State.Csi -> when {
                c.code in 0x40..0x7E -> { state = State.Normal; csiFinal(c, out) }
                c.code in 0x20..0x3F -> if (params.length < MAX_PARAMS) params.append(c)
                c == ESC -> state = State.Esc
                else -> { state = State.Normal; normal(c, out) } // CAN, SUB, \n…: se aborta
            }
            State.Str -> when (c) {
                BEL -> endStr()
                ESC -> state = State.StrEsc
                '\u009C' -> endStr()
                else -> if (capturing) {
                    if (osc.length < MAX_OSC) osc.append(c) else { capturing = false; osc.setLength(0) }
                }
            }
            State.StrEsc -> when (c) {
                '\\' -> endStr()
                ESC -> state = State.StrEsc
                else -> {
                    // Un ESC suelto invalida el OSC sin interrumpir el filtrado.
                    capturing = false
                    osc.setLength(0)
                    state = State.Str
                }
            }
            State.Charset -> state = State.Normal
            State.EscIntermediate -> when {
                c.code in 0x20..0x2F -> Unit
                c.code in 0x30..0x7E -> state = State.Normal
                else -> { state = State.Normal; normal(c, out) }
            }
        }
    }

    private fun normal(c: Char, out: StringBuilder) {
        if (diverting) {
            when {
                c == ESC || c == '\u009B' || c == '\u009D' || c == '\u0090' -> Unit
                c == '\n' || c == '\r' -> { endDivert(out); saved = false }
                c.code < 0x20 || c.code == 0x7F || c.code in 0x80..0x9F -> return
                status.length >= MAX_STATUS -> { endDivert(out); saved = false }
                else -> { status.append(c); return }
            }
        }
        when {
            c == ESC -> state = State.Esc
            c == '\u009B' -> { params.setLength(0); state = State.Csi }
            c == '\u009D' -> startStr(capture = true)
            c == '\u0090' -> startStr(capture = false)
            c == '\n' && markers && lastNl && !heldNl -> heldNl = true
            c == '\n' || c == '\r' || c == '\b' || c == '\t' -> out.append(c)
            c.code < 0x20 || c.code == 0x7F -> Unit
            c.code in 0x80..0x9F -> Unit
            else -> out.append(c)
        }
    }

    private fun startStr(capture: Boolean) {
        osc.setLength(0)
        capturing = capture && onOsc != null
        state = State.Str
    }

    private fun endStr() {
        state = State.Normal
        if (capturing) {
            val payload = osc.toString()
            osc.setLength(0)
            capturing = false
            onOsc?.invoke(payload)
        }
    }

    private fun csiFinal(c: Char, out: StringBuilder) {
        if (!markers) return
        // Leer directamente el parámetro evita construir cadenas por cada cambio de color.
        when (c) {
            's' -> if (params.isEmpty()) saved = true
            'u' -> if (params.isEmpty()) {
                saved = false
                endDivert(null)
            }
            'H', 'f' -> if (saved) {
                endDivert(null)
                diverting = true
            }
            'r' -> regionSet = params.isNotEmpty()
            'K', 'J' -> if (!diverting && params.length <= 1) {
                val mode = params.firstOrNull() ?: '0'
                when {
                    mode == '0' -> out.append(ERASE_EOL)
                    c == 'K' && mode == '1' -> out.append(ERASE_BOL)
                    c == 'K' && mode == '2' -> out.append(ERASE_LINE)
                    c == 'J' && (mode == '2' || mode == '3') -> out.append(CLEAR_SCREEN)
                }
            }
            'A', 'B', 'C', 'D', 'G', 'P', '@', 'X' -> if (!diverting) move(c, out)
        }
    }

    /** Readline usa estos movimientos al editar una línea que ocupa varias filas. */
    private fun move(c: Char, out: StringBuilder) {
        val n = moveCount()
        when (c) {
            'A' -> if (heldNl && regionSet && n == 1) { heldNl = false; regionSet = false } else repeat(n) { out.append(CURSOR_UP) }
            'B' -> repeat(n) { out.append(CURSOR_DOWN) }
            'C' -> repeat(n) { out.append(CURSOR_RIGHT) }
            'D' -> repeat(n) { out.append('\b') }
            'G' -> { out.append('\r'); repeat(n - 1) { out.append(CURSOR_RIGHT) } }
            'P' -> repeat(n) { out.append(DELETE_CHAR) }
            '@' -> repeat(n) { out.append(INSERT_CHAR) }
            'X' -> repeat(n) { out.append(ERASE_CHAR) }
        }
    }

    // Solo cuentan los primeros cinco dígitos, pero una secuencia
    // con un separador o signo en cualquier posición equivale a un movimiento.
    private fun moveCount(): Int {
        var count = 0
        for (i in params.indices) {
            val digit = params[i] - '0'
            if (digit !in 0..9) return 1
            if (i < 5) count = count * 10 + digit
        }
        return count.coerceIn(1, MAX_MOVE)
    }

    companion object {
        const val ESC = '\u001B'
        const val BEL = '\u0007'
        /** Marcas internas (solo con markers = true). Son C0 que el texto real nunca trae tras pasar el filtro. */
        const val ERASE_EOL = '\u0001'
        const val CLEAR_SCREEN = '\u0002'
        /** CSI A/B/C, 1K, 2K, P, @ y X (D sale como `\b`; G como `\r` + derechas). */
        const val CURSOR_UP = '\u0003'
        const val CURSOR_DOWN = '\u0004'
        const val CURSOR_RIGHT = '\u0005'
        const val ERASE_BOL = '\u0006'
        const val ERASE_LINE = '\u000E'
        const val DELETE_CHAR = '\u000F'
        const val INSERT_CHAR = '\u0010'
        const val ERASE_CHAR = '\u0011'
        private const val MAX_MOVE = 512
        private const val MAX_PARAMS = 64
        const val MAX_OSC = 4096
        /** más que esto no es una barra de estado: vuelve al flujo. */
        const val MAX_STATUS = 1024

        /** Quita todo de un texto completo (sin estado ni marcas). */
        fun strip(text: String): String = AnsiStripper().feed(text)
    }
}
