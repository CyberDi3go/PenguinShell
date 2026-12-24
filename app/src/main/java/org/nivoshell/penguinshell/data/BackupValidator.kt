/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.data

/**
 * Validación de una copia de seguridad (tamaño, formato, versión, JSON).
 * Lógica pura, sin Android ni ContentResolver, para poder probarla en JVM.
 */
object BackupValidator {
    const val FORMAT = "penguinshell-backup"
    const val FORMAT_LEGACY = "terminal-launcher-backup"
    const val MAX_BYTES = 512 * 1024
    const val SUPPORTED_VERSION = 1

    sealed class Result {
        data class Ok(val themeId: String?) : Result()
        data class Fail(val message: String) : Result()
    }

    fun validate(bytes: ByteArray): Result {
        if (bytes.size > MAX_BYTES) return Result.Fail("la copia es demasiado grande")
        val text = try {
            String(bytes, Charsets.UTF_8)
        } catch (_: Exception) {
            return Result.Fail("la copia está dañada o no se puede leer")
        }
        val root = try {
            JsonLite.parseObject(text)
        } catch (_: Exception) {
            return Result.Fail("la copia está dañada o no se puede leer")
        }
        val format = root.string("format") ?: ""
        if (format != FORMAT && format != FORMAT_LEGACY) return Result.Fail("no es una copia de PenguinShell")
        val version = root.int("version")
        if (version != SUPPORTED_VERSION) return Result.Fail("versión de la copia no compatible")
        val themeId = root.obj("settings")?.string("themeId")
        return Result.Ok(themeId)
    }

    /** Si el tema no es uno de los conocidos, se deja el actual. */
    fun sanitizeTheme(themeId: String?, current: String): String =
        SettingsStoreImpl.normalizeTheme(themeId) ?: current
}

/** Parser JSON mínimo (objetos, arrays, tipos básicos) para validar copias. */
internal object JsonLite {
    class Obj(private val map: Map<String, Any?>) {
        fun string(key: String): String? = map[key] as? String
        fun int(key: String): Int? = when (val v = map[key]) {
            is Int -> v
            is Long -> v.toInt()
            is Double -> v.toInt()
            else -> null
        }
        fun obj(key: String): Obj? = map[key] as? Obj
    }

    fun parseObject(text: String): Obj {
        val p = Parser(text)
        val v = p.parseValue()
        p.skip()
        require(p.done) { "sobran datos tras el JSON" }
        return v as? Obj ?: error("se esperaba un objeto JSON")
    }

    private class Parser(private val s: String) {
        var i = 0
        val done: Boolean get() = i >= s.length

        fun skip() { while (i < s.length && s[i].isWhitespace()) i++ }

        fun parseValue(): Any? {
            skip()
            if (i >= s.length) error("JSON incompleto")
            return when (s[i]) {
                '{' -> parseObj()
                '[' -> parseArr()
                '"' -> parseStr()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                '-', in '0'..'9' -> parseNum()
                else -> error("elemento JSON inesperado")
            }
        }

        private fun parseObj(): Obj {
            i++ // {
            val map = LinkedHashMap<String, Any?>()
            skip()
            if (peek('}')) { i++; return Obj(map) }
            while (true) {
                skip()
                require(i < s.length && s[i] == '"') { "clave no válida" }
                val k = parseStr()
                skip()
                require(peek(':')) { "missing ':'" }
                i++
                map[k] = parseValue()
                skip()
                when {
                    peek(',') -> i++
                    peek('}') -> { i++; return Obj(map) }
                    else -> error("objeto sin cerrar")
                }
            }
        }

        private fun parseArr(): List<Any?> {
            i++ // [
            val out = ArrayList<Any?>()
            skip()
            if (peek(']')) { i++; return out }
            while (true) {
                out += parseValue()
                skip()
                when {
                    peek(',') -> i++
                    peek(']') -> { i++; return out }
                    else -> error("lista sin cerrar")
                }
            }
        }

        private fun parseStr(): String {
            i++ // "
            val sb = StringBuilder()
            while (i < s.length) {
                when (val c = s[i++]) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (i >= s.length) error("secuencia de escape incompleta")
                        when (val e = s[i++]) {
                            '"', '\\', '/' -> sb.append(e)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                require(i + 4 <= s.length) { "escape Unicode incompleto" }
                                sb.append(s.substring(i, i + 4).toInt(16).toChar())
                                i += 4
                            }
                            else -> error("secuencia de escape no válida")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            error("texto sin cerrar")
        }

        private fun parseNum(): Number {
            val start = i
            if (peek('-')) i++
            require(i < s.length && s[i].isDigit()) { "número no válido" }
            if (s[i] == '0') i++ else while (i < s.length && s[i].isDigit()) i++
            var dec = false
            if (peek('.')) {
                dec = true
                i++
                require(i < s.length && s[i].isDigit()) { "número no válido" }
                while (i < s.length && s[i].isDigit()) i++
            }
            if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                dec = true
                i++
                if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
                require(i < s.length && s[i].isDigit()) { "número no válido" }
                while (i < s.length && s[i].isDigit()) i++
            }
            val raw = s.substring(start, i)
            return if (!dec && raw.toLongOrNull() != null) {
                val l = raw.toLong()
                if (l in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) l.toInt() else l
            } else raw.toDouble()
        }

        private fun expect(w: String) {
            require(s.startsWith(w, i)) { "elemento JSON inesperado" }
            i += w.length
        }

        private fun peek(c: Char) = i < s.length && s[i] == c
    }
}
