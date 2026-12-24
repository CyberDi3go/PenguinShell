/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * regla ÚNICA de qué contraseña de Linux se acepta (alta del primer arranque y
 * `linux passwd`). Lógica pura, sin Android. Nunca recorta ni normaliza: lo que entra es lo que se
 * hashea y lo que llega a la pty.
 *
 * Se rechaza (con un motivo que NUNCA lleva la contraseña): vacía, de más de [MAX_CHARS], con
 * `\n`, `\r`, NUL o cualquier carácter de control (C0, DEL y C1), o con un sustituto UTF-16 suelto
 * (el codificador lo cambiaría por `?` y el hash dejaría de coincidir con lo que se teclea).
 */
object PasswordRules {
    const val MAX_CHARS = 256

    enum class Problem(val message: String) {
        EMPTY("la contraseña está vacía"),
        TOO_LONG("la contraseña es demasiado larga (máximo $MAX_CHARS caracteres)"),
        CONTROL("la contraseña no puede llevar saltos de línea ni otros caracteres de control"),
        INVALID_TEXT("la contraseña tiene un carácter no válido"),
    }

 /** null si vale. */
    fun problem(pw: CharArray): Problem? {
        if (pw.isEmpty()) return Problem.EMPTY
        if (pw.size > MAX_CHARS) return Problem.TOO_LONG
        var i = 0
        while (i < pw.size) {
            val c = pw[i]
            if (c < ' ' || c == '\u007f' || c in '\u0080'..'\u009f') return Problem.CONTROL
            if (Character.isHighSurrogate(c)) {
                if (i + 1 >= pw.size || !Character.isLowSurrogate(pw[i + 1])) return Problem.INVALID_TEXT
                i++
            } else if (Character.isLowSurrogate(c)) return Problem.INVALID_TEXT
            i++
        }
        return null
    }

    fun isValid(pw: CharArray): Boolean = problem(pw) == null

 /** Motivo en una línea (sin la contraseña) o null si vale. */
    fun reject(pw: CharArray): String? = problem(pw)?.message

 /** Igualdad en tiempo constante respecto al contenido (sin crear Strings). */
    fun sameChars(a: CharArray, b: CharArray): Boolean {
        var diff = a.size xor b.size
        val n = maxOf(a.size, b.size)
        for (i in 0 until n) {
            val x = if (i < a.size) a[i].code else 0
            val y = if (i < b.size) b[i].code else 0
            diff = diff or (x xor y)
        }
        return diff == 0
    }

 /** UTF-8 sin pasar por `String`; [pw] debe ser válida. El llamante borra el resultado. */
    fun utf8(pw: CharArray): ByteArray {
        require(isValid(pw)) { "contraseña no válida" }
        val bb = Charsets.UTF_8.newEncoder().encode(java.nio.CharBuffer.wrap(pw))
        val out = ByteArray(bb.remaining())
        bb.get(out)
        if (bb.hasArray()) bb.array().fill(0)
        return out
    }
}
