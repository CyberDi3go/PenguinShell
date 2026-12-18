/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import java.io.ByteArrayOutputStream

/**
 * OSC 7 (`ESC ] 7 ; file://host/ruta BEL` o `ESC \`), con el que el shell avisa del
 * directorio actual. [parse] recibe el contenido del OSC (sin `ESC ]` ni el terminador) y devuelve
 * la ruta absoluta ya decodificada (percent-decoding UTF-8), o null si no es un OSC 7 válido.
 */
object Osc7 {
    fun parse(payload: String): String? {
        if (!payload.startsWith("7;")) return null
        val uri = payload.substring(2)
        if (!uri.startsWith("file://", ignoreCase = true)) return null
        val rest = uri.substring(7)
        val slash = rest.indexOf('/')
        if (slash < 0) return null // sin ruta
        val path = decode(rest.substring(slash)) ?: return null
        if (!path.startsWith("/") || path.any { it.code < 0x20 || it.code == 0x7F }) return null
        return path
    }

 /** Percent-decoding estricto (UTF-8). null si hay un `%` mal formado. `+` se deja tal cual. */
    fun decode(s: String): String? {
        if ('%' !in s) return s
        val out = ByteArrayOutputStream(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '%') {
                if (i + 2 >= s.length) return null
                val hi = Character.digit(s[i + 1], 16)
                val lo = Character.digit(s[i + 2], 16)
                if (hi < 0 || lo < 0) return null
                out.write(hi * 16 + lo)
                i += 3
            } else {
                val next = s.indexOf('%', i).let { if (it < 0) s.length else it }
                val b = s.substring(i, next).toByteArray(Charsets.UTF_8)
                out.write(b, 0, b.size)
                i = next
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
