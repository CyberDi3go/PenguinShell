/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

data class TokenizeResult(val tokens: List<String>, val unclosedQuote: Boolean = false)

/**
 * Divide una línea en tokens respetando comillas simples/dobles y escapes con \\.
 * No ejecuta shell real: solo parsea lo que escribe el usuario.
 */
object Tokenizer {
    fun tokenize(line: String): List<String> = parse(line).tokens

    fun parse(line: String): TokenizeResult {
        val out = ArrayList<String>()
        val buf = StringBuilder()
        var i = 0
        var quote: Char? = null

        fun flush() {
            if (buf.isNotEmpty() || quote != null) {
                out += buf.toString()
                buf.clear()
            }
        }

        while (i < line.length) {
            val c = line[i]
            when {
                quote != null -> {
                    when (c) {
                        '\\' -> {
                            if (i + 1 < line.length) {
                                buf.append(line[i + 1])
                                i += 2
                                continue
                            }
                            buf.append(c)
                        }
                        quote -> quote = null
                        else -> buf.append(c)
                    }
                }
                c == '"' || c == '\'' -> quote = c
                c == '\\' -> {
                    if (i + 1 < line.length) {
                        buf.append(line[i + 1])
                        i += 2
                        continue
                    }
                    buf.append(c)
                }
                c.isWhitespace() -> {
                    if (buf.isNotEmpty()) flush()
                }
                else -> buf.append(c)
            }
            i++
        }
        val unclosed = quote != null
        if (unclosed || buf.isNotEmpty()) flush()
        return TokenizeResult(out, unclosedQuote = unclosed)
    }
}
