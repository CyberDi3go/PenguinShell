/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import java.text.Normalizer
import java.util.Locale

/**
 * Resolución de nombres para la terminal. La clasificación puede sugerir erratas,
 * pero solo [resolve] decide qué coincidencias permiten abrir una aplicación.
 */
object AppMatcher {
    data class App(val label: String, val packageName: String) {
        // La identidad, copy() y equals() solo dependen de los dos valores originales.
        // Las claves no sobreviven a la app ni retienen consultas de teclado.
        internal val folded = fold(label)
        internal val normalized = folded.trim()
        internal val search by lazy(LazyThreadSafetyMode.PUBLICATION) { SearchName(this) }
    }

    /** Se prepara al buscar en la terminal. El inicio móvil solo necesita [App.normalized]. */
    internal class SearchName(app: App) {
        val compact = letters(app.normalized)
        val packageKey = app.packageName.lowercase(Locale.ROOT)
        val words = app.normalized.split(WORD_SPLIT).filter(String::isNotEmpty)
        // El separador reconoce números Unicode que isLetterOrDigit no considera dígitos.
        val typoWords = if (words.all { it.all(Char::isLetterOrDigit) }) words else words.map(::letters)
        val initials = buildString(words.size) { for (word in words) append(word.first()) }
    }

    sealed class Match {
        data object None : Match()
        data class One(val app: App) : Match()
        data class Many(val apps: List<App>) : Match()
    }

    /** Los nombres de salida de emergencia tienen prioridad sobre cualquier app. */
    val EMERGENCY = listOf("home", "exit", "android")

    private val MARKS = Regex("\\p{Mn}+")
    private val WORD_SPLIT = Regex("[^\\p{L}\\p{N}]+")

    /** Conserva los espacios para completar «google » como «Google Maps». */
    internal fun fold(s: String): String {
        if (s.all { it.code < 128 }) return s.lowercase(Locale.ROOT)
        return Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT)
    }

    fun norm(s: String): String = fold(s).trim()

    private fun letters(normalized: String) =
        if (normalized.all(Char::isLetterOrDigit)) normalized else normalized.filter(Char::isLetterOrDigit)

    fun compact(s: String): String = letters(norm(s))

    /** No se consideran iguales dos etiquetas distintas formadas solo por símbolos. */
    fun isExactLabel(query: String, label: String): Boolean {
        val q = norm(query)
        if (q.isEmpty()) return false
        val name = norm(label)
        if (name == q) return true
        val key = letters(q)
        return key.isNotEmpty() && letters(name) == key
    }

    /** Coincidencia exacta y única para un nombre que también figura en el PATH de Linux. */
    internal fun uniqueExact(query: String, apps: Collection<App>): App? {
        val q = norm(query)
        if (q.isEmpty()) return null
        val key = letters(q)
        var found: App? = null
        for (app in apps) {
            if (app.normalized != q && (key.isEmpty() || app.search.compact != key)) continue
            if (found == null) found = app
            else if (app.packageName != found.packageName) return null
        }
        return found
    }

    internal fun isSubsequence(q: String, s: String): Boolean {
        if (q.length < 3) return false
        var i = 0
        for (c in s) { if (c == q[i]) { i++; if (i == q.length) return true } }
        return false
    }

    /**
     * Dos filas por consulta, reutilizadas para todas las etiquetas y prefijos.
     * El límite de 48 se aplica solo al texto candidato de la búsqueda difusa.
     * Cada consulta tiene su propia memoria para permitir búsquedas simultáneas.
     */
    private class EditRows(capacity: Int) {
        private val first = IntArray(capacity + 1)
        private val second = IntArray(capacity + 1)

        fun distance(a: String, b: String, length: Int, max: Int): Int {
            if (kotlin.math.abs(a.length - length) > max) return max + 1
            var prev = first
            var cur = second
            for (j in 0..length) prev[j] = j
            for (i in 1..a.length) {
                cur[0] = i
                var rowMin = i
                for (j in 1..length) {
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                    if (cur[j] < rowMin) rowMin = cur[j]
                }
                if (rowMin > max) return max + 1
                val tmp = prev
                prev = cur
                cur = tmp
            }
            return prev[length]
        }

        fun isTypo(key: String, label: String, words: List<String>): Boolean {
            val max = if (key.length < 8) 1 else 2
            val length = minOf(label.length, MAX_FUZZY_CHARS)
            if (distance(key, label, length, max) <= max) return true
            // No crear subcadenas ni comparar dos veces la etiqueta entera.
            for (n in key.length - 1..key.length + 1) {
                if (n in 1 until length && distance(key, label, n, max) <= max) return true
            }
            for (word in words) {
                val n = minOf(word.length, MAX_FUZZY_CHARS)
                if (n >= 4 && distance(key, word, n, max) <= max) return true
            }
            return false
        }
    }

    internal fun editDistance(a: String, b: String, max: Int): Int =
        EditRows(b.length).distance(a, b, b.length, max)

    /** La línea tecleada es solo un nombre: sin `; | & $ \\ " ` ` ni `<` `>` ni saltos de línea. */
    fun isPlainName(s: String): Boolean =
        s.isNotBlank() && s.length <= MAX_NAME_CHARS && s.none { it in UNSAFE_CHARS || it.isISOControl() }

    /** Escapa el argumento de `open` antes de pasarlo por el tokenizador. */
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

    /** Una consulta se normaliza una vez, independientemente del tamaño del catálogo. */
    private class Query(input: String) {
        val text = norm(input)
        private val compact = letters(text).ifEmpty {
            // Los emoji son nombres válidos. La puntuación por sí sola no selecciona una app.
            if (text.any { !it.isWhitespace() && !it.category.code.startsWith("P") }) text else ""
        }
        private var edits: EditRows? = null

        fun score(app: App, fuzzy: Boolean = true): Int? {
            if (compact.isEmpty()) return null
            val label = app.normalized
            val name = app.search
            val key = name.compact.ifEmpty { label }
            return when {
                label == text || key == compact -> 0
                label.startsWith(text) || key.startsWith(compact) -> 1
                name.words.any { it.startsWith(text) } -> 2
                text.length >= 2 && name.initials.startsWith(text) -> 3
                label.contains(text) || key.contains(compact) -> 4
                text.length >= 3 && text in name.packageKey -> 4
                !fuzzy -> null
                isSubsequence(compact, key) -> 5
                compact.length in 4..MAX_FUZZY_CHARS + 2 && typo(key, name.typoWords) -> 5
                else -> null
            }
        }

        private fun typo(key: String, words: List<String>): Boolean {
            val rows = edits ?: EditRows(MAX_FUZZY_CHARS).also { edits = it }
            return rows.isTypo(compact, key, words)
        }
    }

    fun score(query: String, app: App): Int? = Query(query).score(app)

    /** Comparte la consulta en `apps` y los selectores de Android, sin sugerencias difusas. */
    internal fun labelFilter(input: String): (App) -> Boolean {
        val query = Query(input)
        return { app ->
            query.score(app, fuzzy = false) != null || app.packageName.contains(input, ignoreCase = true)
        }
    }

    private data class Candidate(val score: Int, val app: App)

    /** La ordenación es estable para conservar la prioridad de uso en los empates. */
    fun rank(query: String, apps: Collection<App>, keepOrder: Boolean = false): List<App> =
        ranked(Query(query), apps, keepOrder, fuzzyOnly = false)

    private fun ranked(q: Query, apps: Collection<App>, keepOrder: Boolean, fuzzyOnly: Boolean): List<App> {
        val matches = ArrayList<Candidate>()
        for (app in apps) {
            val score = q.score(app) ?: continue
            if (!fuzzyOnly || score == 5) matches.add(Candidate(score, app))
        }
        if (keepOrder) matches.sortBy { it.score }
        else matches.sortWith(compareBy({ it.score }, { it.app.normalized }))
        val seen = HashSet<String>()
        val result = ArrayList<App>(matches.size)
        for (match in matches) if (seen.add(match.app.packageName)) result.add(match.app)
        return result
    }

    /** Una coincidencia difusa solo sirve para sugerir. Nunca abre una app. */
    fun resolve(query: String, apps: Collection<App>): Match {
        val q = Query(query)
        val scored = apps.mapNotNull { a -> q.score(a)?.let { it to a } }
            .distinctBy { it.second.packageName }
        if (scored.isEmpty()) return Match.None
        val exact = scored.filter { it.first == 0 }.map { it.second }
        if (exact.size == 1) return Match.One(exact[0])
        if (exact.size > 1) return Match.Many(exact.sortedBy { it.normalized })
        val strong = scored.filter { it.first in 1..3 }.map { it.second }
        if (strong.size == 1) return Match.One(strong[0])
        if (strong.size > 1) {
            clearWinner(query, strong)?.let { return Match.One(it) }
            val ordered = scored.filter { it.first in 1..3 }
                .sortedWith(compareBy({ it.first }, { it.second.normalized }))
            return Match.Many(ordered.map { it.second })
        }
        val weak = scored.filter { it.first == 4 }.map { it.second }
        if (weak.isEmpty()) return Match.None
        return if (weak.size == 1) Match.One(weak[0]) else Match.Many(weak.sortedBy { it.normalized })
    }

    /** Exige una ventaja clara de cobertura frente a la segunda candidata. */
    internal fun clearWinner(query: String, cands: List<App>): App? {
        val qc = compact(query).length.toDouble()
        if (qc == 0.0) return null
        var winner: App? = null
        var best = 0.0
        var second = 0.0
        for (app in cands) {
            val coverage = qc / app.search.compact.length.coerceAtLeast(1)
            if (coverage > best) {
                second = best
                best = coverage
                winner = app
            } else if (coverage > second) {
                // Incluir los empates impide abrir una aplicación por orden de catálogo.
                second = coverage
            }
        }
        return winner?.takeIf { best >= 0.5 && best - second >= 0.25 }
    }

    /** Sugerencias de ortografía para «command not found». */
    fun weak(query: String, apps: Collection<App>): List<App> =
        ranked(Query(query), apps, keepOrder = false, fuzzyOnly = true)
}
