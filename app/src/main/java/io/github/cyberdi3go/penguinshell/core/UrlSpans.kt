/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * URLs pulsables en la salida. Solo `http://` y `https://` (nada de `file:`, `intent:` ni
 * `javascript:`). Se quitan los signos de puntuación finales y un `)` que no abre dentro de la URL.
 * Tocar una abre el navegador por el sistema (ACTION_VIEW): sin permisos nuevos.
 */
object UrlSpans {
    private val URL = Regex("""https?://[^\s<>"'`\u0000-\u001f]+""", RegexOption.IGNORE_CASE)
    private const val TRAILING = ".,;:!?'\"]}>"
    const val MAX_LEN = 2048

 /**
 * `open`/`browse` solo abren webs. Sin esquema se supone https; cualquier otro esquema
 * (intent:, file:, content:, javascript:, data:, market:…) se rechaza. null = no se abre.
 */
    fun webUrl(raw: String): String? {
        val s = raw.trim()
        if (s.isEmpty() || s.length > MAX_LEN || s.any { it <= ' ' || it == '\u007f' }) return null
        val colon = s.indexOf(':')
        val schemeLike = colon > 0 && s.substring(0, colon).all { it.isLetterOrDigit() || it in "+-." } && s[0].isLetter()
        val full = when {
            s.startsWith("http://", true) || s.startsWith("https://", true) -> s
 // «host:puerto/…» sin esquema es una web; «algo:» con otra cosa es un esquema y se rechaza.
            schemeLike && !s.substring(colon + 1).takeWhile { it != '/' && it != '?' && it != '#' }.let { it.isNotEmpty() && it.all(Char::isDigit) } -> return null
            else -> "https://$s"
        }
        val host = full.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
        return if (host.isEmpty() || host.startsWith(':')) null else full
    }

    data class Span(val start: Int, val end: Int, val url: String)

    fun find(text: String): List<Span> {
        if (text.length < 8 || !(text.contains("http://", true) || text.contains("https://", true))) return emptyList()
        return URL.findAll(text).mapNotNull { m ->
            var end = m.range.last + 1
            while (end > m.range.first) {
                val c = text[end - 1]
                val unbalancedParen = c == ')' && text.substring(m.range.first, end).count { it == '(' } < text.substring(m.range.first, end).count { it == ')' }
                if (c in TRAILING || unbalancedParen) end-- else break
            }
            val url = text.substring(m.range.first, end)
            val host = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
            if (host.isEmpty() || url.length > MAX_LEN) null else Span(m.range.first, end, url)
        }.toList()
    }
}
