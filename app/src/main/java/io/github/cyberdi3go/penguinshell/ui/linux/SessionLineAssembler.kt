/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

/** Lo que sale de un trozo: líneas terminadas, la línea en curso y si hay que limpiar la pantalla antes. */
data class LineChunk(
    val completed: List<String>,
    val current: String,
    val cleared: Boolean = false,
)

/**
 * 2.0.0-alpha1: convierte el texto ya limpio de [AnsiStripper] en líneas, como haría una terminal
 * sencilla: `\n` termina la línea, `\r` vuelve al principio (lo siguiente sobrescribe, como en las
 * barras de progreso), `\b` retrocede un carácter, `\t` salta a la siguiente columna múltiplo de 8.
 * Entiende las marcas de [AnsiStripper]. Lógica pura.
 *
 * la línea en curso es una zona de filas de [cols] columnas con ajuste automático,
 * como en el pty. Así readline puede subir de fila (`ESC[A`), reescribir el prompt y bajar sin que
 * se duplique: solo se da por terminada la línea con un `\n` en la última fila de la zona.
 * Hacia fuera, la zona sale como una sola línea lógica (la UI hace su propio ajuste).
 */
class SessionLineAssembler(private val maxLineChars: Int = MAX_LINE, private val maxCompleted: Int = MAX_COMPLETED) {
 /** Columnas del pty (lo que readline cree que mide la pantalla). Las pone el controlador al redimensionar. */
    @Volatile var cols: Int = DEFAULT_COLS
        set(v) { field = v.coerceIn(MIN_COLS, MAX_COLS) }

    private val rows = arrayListOf(StringBuilder())
    private var row = 0
    private var col = 0

 /** Línea en curso (p. ej. el prompt de bash mientras se escribe). */
    val current: String get() = joined()

    fun feed(text: String): LineChunk {
        val done = ArrayList<String>()
        var cleared = false
        for (c in text) {
            when (c) {
                '\n' -> newline(done)
                '\r' -> col = 0
                '\b' -> col = if (col >= cols) cols - 2 else maxOf(col - 1, 0)
                '\t' -> {
                    val next = minOf((col / TAB + 1) * TAB, cols - 1)
                    while (col < next) put(' ')
                }
                AnsiStripper.ERASE_EOL -> cur().let { if (col < it.length) it.setLength(col) }
                AnsiStripper.ERASE_BOL -> cur().let { r -> for (i in 0..minOf(col, r.length - 1)) r.setCharAt(i, ' ') }
                AnsiStripper.ERASE_LINE -> cur().setLength(0)
                AnsiStripper.CURSOR_UP -> if (row > 0) row--
                AnsiStripper.CURSOR_DOWN -> if (row < rows.size - 1) row++
                AnsiStripper.CURSOR_RIGHT -> if (col < cols - 1) col++
                AnsiStripper.DELETE_CHAR -> cur().let { if (col < it.length) it.deleteCharAt(col) }
                AnsiStripper.INSERT_CHAR -> cur().let { r ->
                    if (col < r.length) { r.insert(col, ' '); if (r.length > cols) r.setLength(cols) }
                }
                AnsiStripper.ERASE_CHAR -> cur().let { if (col < it.length) it.setCharAt(col, ' ') }
                AnsiStripper.CLEAR_SCREEN -> {
                    done.clear()
                    cleared = true
 // Como `clear`: la pantalla queda vacía y la línea en curso se mantiene.
                }
                else -> put(c)
            }
            if (size() >= maxLineChars) commit(done)
            if (done.size >= maxCompleted * 2) {
                val keep = done.subList(done.size - maxCompleted, done.size).toList()
                done.clear()
                done.addAll(keep)
            }
        }
        val completed = if (done.size > maxCompleted) done.subList(done.size - maxCompleted, done.size) else done
        return LineChunk(completed, joined(), cleared)
    }

 /** Termina la línea en curso aunque no haya llegado `\n` (al cerrar la sesión). Null si estaba vacía. */
    fun flush(): String? {
        val s = joined()
        reset()
        return s.ifEmpty { null }
    }

    private fun cur() = rows[row]

    private fun put(c: Char) {
        if (col >= cols) { // ajuste diferido, como xterm: salta al escribir el siguiente carácter
            col = 0
            row++
            if (row == rows.size) rows += StringBuilder()
        }
        val r = cur()
        while (r.length < col) r.append(' ')
        if (col < r.length) r.setCharAt(col, c) else r.append(c)
        col++
    }

    private fun newline(done: MutableList<String>) {
        if (row < rows.size - 1) { row++; return } // baja a una fila que ya era de esta línea
        commit(done)
    }

    private fun commit(done: MutableList<String>) {
        done += joined()
        reset()
    }

    private fun reset() {
        rows.clear(); rows += StringBuilder()
        row = 0; col = 0
    }

    private fun size() = rows.sumOf { it.length }

 /** Las filas forman una línea lógica: cada fila menos la última ocupa [cols] columnas. */
    private fun joined(): String {
        if (rows.size == 1) return rows[0].toString()
        var last = rows.size - 1
        while (last > 0 && rows[last].isEmpty()) last--
        val sb = StringBuilder()
        for (i in 0..last) {
            sb.append(rows[i])
            if (i < last) repeat(cols - rows[i].length) { sb.append(' ') }
        }
        return sb.toString()
    }

    companion object {
        const val TAB = 8
        const val MAX_LINE = 4000
        const val MAX_COMPLETED = 5000
        const val DEFAULT_COLS = 80
        private const val MIN_COLS = 10
        private const val MAX_COLS = 1000
    }
}
