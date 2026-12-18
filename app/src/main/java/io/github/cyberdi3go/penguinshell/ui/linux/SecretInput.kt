/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction

/**
 * origen de una contraseña escrita (un `Editable` de un `EditText` de la
 * plataforma en la app, o uno falso en los tests). Nunca se pasa por `String`.
 */
interface SecretSource {
    val length: Int
 /** Como `GetChars.getChars`: copia [start, end) a [dest] desde [destOff]. */
    fun getChars(start: Int, end: Int, dest: CharArray, destOff: Int)
 /** Vacía el búfer (`Editable.clear()`). */
    fun clear()
}

/** lectura, entrega y borrado de contraseñas sin `String`. Lógica pura. */
object SecretInput {
    const val MAX_CHARS = 256

    fun tooLong(src: SecretSource): Boolean = src.length > MAX_CHARS

 /** true si hay un carácter de control; el array temporal se borra al salir. */
    fun hasControl(src: SecretSource): Boolean {
        val c = read(src)
        return try { c.any { Character.isISOControl(it) } } finally { wipe(c) }
    }

 /** Copia el contenido a un CharArray nuevo (quien llama lo borra con [wipe]). */
    fun read(src: SecretSource): CharArray {
        val n = src.length.coerceIn(0, MAX_CHARS)
        val out = CharArray(n)
        if (n > 0) src.getChars(0, n, out, 0)
        return out
    }

 /**
 * Lee [src], se lo da a [sink] y, pase lo que pase, pone el array a cero y vacía [src].
 * Devuelve lo que diga [sink] (false si lanza).
 */
    fun submit(src: SecretSource, sink: (CharArray) -> Boolean): Boolean {
 // nunca se recorta en silencio; demasiado larga = no se envía nada.
        if (tooLong(src)) { src.clear(); return false }
        val chars = read(src)
 // el envío termina en un único `\n`; un carácter de control no se manda nunca.
        if (chars.any { Character.isISOControl(it) }) { wipe(chars); src.clear(); return false }
        return try {
            runCatching { sink(chars) }.getOrDefault(false)
        } finally {
            wipe(chars)
            src.clear()
        }
    }

 /** UTF-8 sin pasar por `String`, con `\n` opcional al final. El llamante borra el resultado. */
    fun utf8(chars: CharArray, newline: Boolean): ByteArray {
        val enc = Charsets.UTF_8.newEncoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        val bb: ByteBuffer = enc.encode(CharBuffer.wrap(chars))
        val n = bb.remaining()
        val out = ByteArray(n + if (newline) 1 else 0)
        bb.get(out, 0, n)
        if (newline) out[n] = '\n'.code.toByte()
 // Borra el búfer intermedio del codificador.
        if (bb.hasArray()) bb.array().fill(0)
        return out
    }

    fun wipe(chars: CharArray) = chars.fill('\u0000')
    fun wipe(bytes: ByteArray) = bytes.fill(0)
}
