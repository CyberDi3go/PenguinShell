/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * pegar en la línea (pulsación larga sobre la línea de órdenes). Pura. Solo INSERTA texto:
 * nunca ejecuta. Los saltos de línea pasan a espacio (un pegado de varias líneas no puede lanzar
 * varias órdenes con Intro de por medio) y los caracteres de control se descartan.
 */
object PasteRules {
    const val MAX_CHARS = 4_096

    fun sanitize(raw: CharSequence?): String? {
        if (raw.isNullOrEmpty()) return null
        val sb = StringBuilder()
        for (ch in raw) {
            if (ch == '\n' || ch == '\r' || ch == '\t') { if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' '); continue }
            if (ch.code < 0x20 || ch.code == 0x7F) continue
            sb.append(ch)
            if (sb.length >= MAX_CHARS) break
        }
        val t = sb.toString().trim()
        return t.ifEmpty { null }
    }

 /** Texto resultante y posición del cursor tras insertar [paste] en [text] reemplazando [selStart, selEnd). */
    fun insert(text: String, selStart: Int, selEnd: Int, paste: String): Pair<String, Int> {
        val a = minOf(selStart, selEnd).coerceIn(0, text.length)
        val b = maxOf(selStart, selEnd).coerceIn(0, text.length)
        return (text.substring(0, a) + paste + text.substring(b)) to (a + paste.length)
    }
}
