/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import java.security.SecureRandom

/**
 * nonce por sesión de las marcas de prompt. 32 caracteres hex de [SecureRandom].
 * Solo vive en memoria (CharArray, nunca String) y se pone a cero con [wipe]. Va a bash por el
 * PTY en una línea oculta, a una variable NO exportada; nunca a disco, al entorno ni al log.
 */
class Nonce private constructor(private val chars: CharArray) {
    @Volatile var wiped = false
        private set

 /** Comparación en tiempo constante con [s] (lo recibido en una marca). */
    fun matches(s: CharSequence): Boolean {
        if (wiped || s.length != chars.size) return false
        var diff = 0
        for (i in chars.indices) diff = diff or (chars[i].code xor s[i].code)
        return diff == 0
    }

 /** Copia en bytes ASCII (quien la usa la pone a cero tras escribirla). */
    fun bytes(): ByteArray = ByteArray(chars.size) { chars[it].code.toByte() }

    fun wipe() {
        chars.fill('\u0000')
        wiped = true
    }

    companion object {
        const val LENGTH = 32
        private val HEX = "0123456789abcdef".toCharArray()

        fun create(random: SecureRandom = SecureRandom()): Nonce {
            val b = ByteArray(LENGTH / 2)
            random.nextBytes(b)
            val c = CharArray(LENGTH)
            for (i in b.indices) {
                val v = b[i].toInt() and 0xff
                c[2 * i] = HEX[v ushr 4]; c[2 * i + 1] = HEX[v and 0xf]
            }
            b.fill(0)
            return Nonce(c)
        }
    }
}

/**
 * marcas que bash emite en cada prompt (y en las consultas de TAB):
 * `ESC ] 6973 ; <nonce> ; p ; <código> ; <cwd en base64> BEL` y
 * `ESC ] 6973 ; <nonce> ; c ; <candidatos NUL-separados en base64> BEL`.
 *
 * Las marcas solo informan (cwd, código de salida, libre), nunca ejecutan nada. Una marca con un
 * nonce que no vale (o mal formada) se deja como texto visible (`^[` en lugar de ESC) y no cambia
 * nada. Admite marcas partidas entre trozos de salida.
 */
class MarkFilter(private val maxBody: Int = MAX_BODY) {
    sealed interface Piece {
        data class Text(val text: String) : Piece
 /** [who] lo que devolvió la comprobación del nonce (p. ej. usuario o root). */
        data class Prompt(val who: Any, val exitCode: Int?, val cwd: String?) : Piece
        data class Completion(val who: Any, val candidates: List<String>) : Piece
 /** trap EXIT de la shell con nonce: bash termina por `exit`/`logout`/EOF. */
        data class Exit(val who: Any, val exitCode: Int?) : Piece
    }

    private val pending = StringBuilder()

 /**
 * Separa [text] en texto y marcas válidas. [check] recibe el nonce de la marca y devuelve a
 * quién pertenece (o null si no vale).
 */
    fun feed(text: String, check: (CharSequence) -> Any?): List<Piece> {
        val out = ArrayList<Piece>()
        val buf = if (pending.isEmpty()) text else pending.append(text).toString().also { pending.setLength(0) }
        val vis = StringBuilder()
        var i = 0
        while (i < buf.length) {
            val start = buf.indexOf(PREFIX_START, i)
            if (start < 0) { vis.append(buf, i, buf.length); break }
            vis.append(buf, i, start)
 // ¿Prefijo completo?
            val avail = buf.length - start
            if (avail < PREFIX.length) {
                if (PREFIX.startsWith(buf.substring(start))) { pending.append(buf, start, buf.length); break }
                vis.append(buf[start]); i = start + 1; continue
            }
            if (!buf.startsWith(PREFIX, start)) { vis.append(buf[start]); i = start + 1; continue }
            val bodyStart = start + PREFIX.length
            var end = -1; var termLen = 0
            var j = bodyStart
            while (j < buf.length && j - bodyStart <= maxBody) {
                val c = buf[j]
                if (c == '\u0007') { end = j; termLen = 1; break }
                if (c == '\u001b') {
                    if (j + 1 < buf.length) { if (buf[j + 1] == '\\') { end = j; termLen = 2 }; break }
                    j = buf.length; break
                }
                j++
            }
            if (end < 0) {
                if (j >= buf.length && buf.length - bodyStart <= maxBody) { pending.append(buf, start, buf.length); break }
 // Demasiado larga o cortada por otro ESC: texto.
                vis.append(ESC_TEXT).append(buf, start + 1, minOf(j, buf.length)); i = minOf(j, buf.length); continue
            }
            val body = buf.substring(bodyStart, end)
            val piece = parse(body, check)
            if (piece == null) {
                vis.append(ESC_TEXT).append(buf, start + 1, end).append(if (termLen == 1) "^G" else "^[\\")
            } else {
                if (vis.isNotEmpty()) { out += Piece.Text(vis.toString()); vis.setLength(0) }
                out += piece
            }
            i = end + termLen
        }
        if (vis.isNotEmpty()) out += Piece.Text(vis.toString())
        return out
    }

 /** Lo que quede a medias (al cerrar la sesión): como texto visible. */
    fun flush(): String = pending.toString().replace("\u001b", ESC_TEXT).also { pending.setLength(0) }

    private fun parse(body: String, check: (CharSequence) -> Any?): Piece? {
        val f = body.split(';')
        if (f.size < 2) return null
        val who = check(f[0]) ?: return null
        return when (f[1]) {
            "p" -> if (f.size != 4) null else Piece.Prompt(who, f[2].toIntOrNull(), decodeText(f[3]))
            "c" -> if (f.size != 3) null else Piece.Completion(who, decodeList(f[2]))
            "x" -> if (f.size != 3) null else Piece.Exit(who, f[2].toIntOrNull())
            else -> null
        }
    }

    companion object {
        const val PREFIX = "\u001b]6973;"
        private const val PREFIX_START = '\u001b'
        private const val ESC_TEXT = "^["
        const val MAX_BODY = 96 * 1024
        const val MAX_CANDIDATES = 200
        const val MAX_CANDIDATE_LEN = 255

        private fun b64(s: String): ByteArray? =
            if (s.isEmpty()) ByteArray(0) else runCatching { java.util.Base64.getDecoder().decode(s) }.getOrNull()

        fun decodeText(s: String): String? = b64(s)?.toString(Charsets.UTF_8)?.takeIf { it.length <= 4096 }

 /** Candidatos separados por NUL; límite de cantidad y de longitud (datos no confiables). */
        fun decodeList(s: String): List<String> {
            val raw = b64(s)?.toString(Charsets.UTF_8) ?: return emptyList()
            return raw.split('\u0000').asSequence().filter { it.isNotEmpty() && it.length <= MAX_CANDIDATE_LEN }
                .distinct().take(MAX_CANDIDATES).toList()
        }
    }
}
