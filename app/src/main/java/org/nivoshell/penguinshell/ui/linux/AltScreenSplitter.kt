/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

/**
 * Separa la salida cruda del pty en tramos de vista normal y de pantalla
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
        val text = if (carry.isEmpty()) chunk else carry + chunk
        carry = ""
        val out = ArrayList<Part>(2)
        var i = 0
        var segStart = 0
        while (i < text.length) {
            i = text.indexOf(VtScreen.ESC, i)
            if (i < 0) break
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
            // Solo una marca incompleta al final necesita guardarse. Copiar todo el sufijo
            // por cada ESC convertiría una ráfaga de colores ANSI en trabajo cuadrático.
            val remaining = text.length - i
            if (remaining < LONGEST && markers.any { it.regionMatches(0, text, i, remaining) }) {
                emit(out, text.substring(segStart, i))
                carry = text.substring(i)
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
        private val ENTER = arrayOf("\u001B[?1049h", "\u001B[?1047h", "\u001B[?47h")
        private val EXIT = arrayOf("\u001B[?1049l", "\u001B[?1047l", "\u001B[?47l")
        private const val LONGEST = 8

        private val ESCAPES = Regex("\u001B(\\[[\\x20-\\x3F]*[\\x40-\\x7E]|\\][^\\u0007\\u001B]*(\\u0007|\\u001B\\\\)?|[\\x20-\\x2F]*[\\x30-\\x7E])")

        /** ¿Hay algo visible (no solo secuencias de escape, `\r` o controles)? */
        fun hasVisibleText(s: CharSequence): Boolean =
            ESCAPES.replace(s, "").any { it == '\n' || (it.code >= 0x20 && it.code != 0x7F) }
    }
}
