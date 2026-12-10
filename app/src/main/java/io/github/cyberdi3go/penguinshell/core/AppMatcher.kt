/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import java.text.Normalizer
import java.util.Locale

/**
 * Busca apps por unas pocas letras. Lógica pura, sin Android.
 * Regla de seguridad (QA): si hay más de una candidata, nunca se abre ninguna sola.
 */
object AppMatcher {

    data class App(val label: String, val packageName: String)

    sealed class Match {
        data object None : Match()
        data class One(val app: App) : Match()
        data class Many(val apps: List<App>) : Match()
    }

 /** Nombres de salida de emergencia: siempre por delante de cualquier app. */
    val EMERGENCY = listOf("home", "exit", "android")

 // 1.2.7: regex precompiladas (antes se compilaban por app y por tecla: lento con 300+ apps).
    private val MARKS = Regex("\\p{Mn}+")
    private val WORD_SPLIT = Regex("[^\\p{L}\\p{N}]+")

    fun norm(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(MARKS, "")
            .lowercase(Locale.ROOT)
            .trim()

 /**
 * solo letras y dígitos tras [norm]. Así `camara` encuentra Cámara y `mcdonalds`
 * encuentra McDonald's (se ignoran apóstrofes, guiones, espacios y diacríticos).
 */
    fun compact(s: String): String = norm(s).filter { it.isLetterOrDigit() }

 /**
 * [query] es el nombre EXACTO de la etiqueta, sin distinguir mayúsculas, tildes,
 * espacios ni signos («firefox» = «Firefox», «mcdonalds» = «McDonald's»).
 */
    fun isExactLabel(query: String, label: String): Boolean {
        val q = norm(query)
        if (q.isEmpty()) return false
        if (norm(label) == q) return true
        val qc = compact(query)
        return qc.isNotEmpty() && compact(label) == qc
    }

 /** 1.2.7: letras en orden, con huecos («wtsp» → «whatsapp»). Solo para 3+ letras. */
    internal fun isSubsequence(q: String, s: String): Boolean {
        if (q.length < 3) return false
        var i = 0
        for (c in s) { if (c == q[i]) { i++; if (i == q.length) return true } }
        return false
    }

 /** distancia de edición de Levenshtein con tope (se corta en cuanto supera [max]). */
    internal fun editDistance(a: String, b: String, max: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > max) return max + 1
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (cur[j] < rowMin) rowMin = cur[j]
            }
            if (rowMin > max) return max + 1
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

 /** errata pequeña («whatsap», «camra»): 1 fallo de 4 a 7 letras, 2 de 8 en adelante. */
    internal fun isTypo(qc: String, lc: String, words: List<String>): Boolean {
        val max = when { qc.length < 4 -> return false; qc.length < 8 -> 1; else -> 2 }
        val l = lc.take(MAX_FUZZY_CHARS)
        if (editDistance(qc, l, max) <= max) return true
 // Como inicio de la etiqueta («whatsap» ~ «whatsapp business») o como una de sus palabras.
        for (n in qc.length - 1..qc.length + 1) if (n in 1..l.length && editDistance(qc, l.take(n), max) <= max) return true
        return words.any { w -> w.length >= 4 && editDistance(qc, w.take(MAX_FUZZY_CHARS), max) <= max }
    }

 /** la línea tecleada es solo un nombre: sin `; | & $ \\ " ` ` ni `<` `>` ni saltos de línea. */
    fun isPlainName(s: String): Boolean =
        s.isNotBlank() && s.length <= MAX_NAME_CHARS && s.none { it in UNSAFE_CHARS || it.isISOControl() }

 /**
 * el nombre listo para ir como argumento de `open` sin que el tokenizador, las
 * variables ni el encadenado lo toquen. Un nombre normal queda tal cual.
 */
    fun quoteArg(s: String): String {
        if (s.none { it in QUOTE_TRIGGERS }) return s
        val b = StringBuilder("\"")
        for (c in s) { if (c == '\\' || c == '"' || c == '$') b.append('\\'); b.append(c) }
        return b.append('"').toString()
    }

    private const val MAX_FUZZY_CHARS = 48
    private const val MAX_NAME_CHARS = 128
    private const val UNSAFE_CHARS = ";|&$\\\"`<>"
    private const val QUOTE_TRIGGERS = "'\"\\$;|&#`<>()"

 /** 0 = exacto, 1 = empieza por, 2 = empieza palabra, 3 = iniciales, 4 = contiene, 5 = letras en orden o errata, null = no. */
    fun score(query: String, app: App): Int? {
        val q = norm(query)
        if (q.isEmpty()) return null
 // Lo escrito solo de signos de puntuación o espacios (p. ej. `'-`) no coincide con nada.
 // Si lleva símbolos o emoji (`🎮`), se busca con lo escrito tal cual.
        val qc = compact(query).ifEmpty {
            if (q.none { !it.isWhitespace() && !it.category.code.startsWith("P") }) return null
            q
        }
        val label = norm(app.label)
 // Etiqueta solo de símbolos o emoji: se usa la original normalizada en vez de una vacía.
        val lc = compact(app.label).ifEmpty { label }
        val words = label.split(WORD_SPLIT).filter { it.isNotEmpty() }
        return when {
            label == q || lc == qc -> 0
            label.startsWith(q) || lc.startsWith(qc) -> 1
            words.any { it.startsWith(q) } -> 2
            q.length >= 2 && words.size >= q.length && words.joinToString("") { it.take(1) }.startsWith(q) -> 3
            label.contains(q) || lc.contains(qc) -> 4
            app.packageName.lowercase(Locale.ROOT).contains(q) && q.length >= 3 -> 4
            isSubsequence(qc, lc) || isTypo(qc, lc, words.map { compact(it) }) -> 5
            else -> null
        }
    }

 /** Apps que coinciden, de la mejor a la peor; a igualdad, por nombre. */
    fun rank(query: String, apps: Collection<App>, keepOrder: Boolean = false): List<App> =
        apps.mapNotNull { a -> score(query, a)?.let { Triple(it, if (keepOrder) "" else norm(a.label), a) } }
 // 1.2.13: keepOrder = a igual puntuación, se respeta el orden de entrada (uso reciente/frecuente).
            .sortedWith(compareBy<Triple<Int, String, App>>({ it.first }, { it.second }))
            .map { it.third }
            .distinctBy { it.packageName }

 /**
 * Qué abrir con lo escrito:
 * - un único nombre exacto: esa app;
 * - si no, entre las que empiezan por / empiezan palabra / iniciales: solo si hay una;
 * - si no hay ninguna de esas, entre las que la contienen: solo si hay una;
 * - varias: se listan y no se abre ninguna.
 */
    fun resolve(query: String, apps: Collection<App>): Match {
        val scored = apps.mapNotNull { a -> score(query, a)?.let { it to a } }
            .distinctBy { it.second.packageName }
        if (scored.isEmpty()) return Match.None
        val exact = scored.filter { it.first == 0 }.map { it.second }
        if (exact.size == 1) return Match.One(exact[0])
        if (exact.size > 1) return Match.Many(sorted(exact))
        val strong = scored.filter { it.first in 1..3 }.map { it.second }
        if (strong.size == 1) return Match.One(strong[0])
        if (strong.size > 1) return clearWinner(query, strong)?.let { Match.One(it) } ?: Match.Many(rank(query, strong))
 // Las coincidencias difusas (5) solo sugieren: nunca abren una app ni sustituyen un error.
        val weak = scored.filter { it.first == 4 }.map { it.second }
        if (weak.isEmpty()) return Match.None
        return if (weak.size == 1) Match.One(weak[0]) else Match.Many(rank(query, weak))
    }

 /**
 * entre varias candidatas fuertes, gana la que cubre mucho más de lo escrito que la
 * segunda («whats» → WhatsApp frente a WhatsApp Business). Con poca ventaja no se adivina.
 */
    internal fun clearWinner(query: String, cands: List<App>): App? {
        val qc = compact(query).length.toDouble()
        if (qc == 0.0) return null
        val r = cands.map { it to qc / compact(it.label).length.coerceAtLeast(1) }.sortedByDescending { it.second }
        return if (r[0].second >= 0.5 && r[0].second - r[1].second >= 0.25) r[0].first else null
    }

 /** apps solo parecidas (letras en orden o errata): se sugieren, nunca se abren solas. */
    fun weak(query: String, apps: Collection<App>): List<App> =
        rank(query, apps.filter { score(query, it) == 5 })

    private fun sorted(l: List<App>) = l.map { norm(it.label) to it }.sortedBy { it.first }.map { it.second }
}
