// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.core.AppMatcher.App
import java.util.Locale

/**
 * Predictions for one visible catalog. Keep this instance with the current
 * VisibleAppIndex. Nothing survives a catalog change or records a user's input.
 * A prediction is never an instruction to launch an app.
 */
internal class MobileSuggestions(index: VisibleAppIndex) {
    private val visible = LinkedHashMap<String, Entry>(index.apps.size).apply {
        for (app in index.apps) getOrPut(app.packageName) { Entry(app) }
    }

    private class Entry(val app: App) {
        val key = app.packageName.lowercase(Locale.ROOT)
        val label = AppMatcher.norm(app.label)
        val compact = label.filter(Char::isLetterOrDigit)
        // Keep both the unbroken name and word boundaries in YouTube or WhatsApp.
        val words = (if (camel.containsMatchIn(app.label))
            AppMatcher.norm(camel.replace(app.label, " ")) else label)
            .split(boundary).filter(String::isNotEmpty).toTypedArray()
        val initials = buildString { for (word in words) append(word.first()) }
    }

    private class Query(input: String) {
        val text = AppMatcher.norm(input)
        val compact = text.filter(Char::isLetterOrDigit)
        val identifier = '.' in text || '/' in text || '@' in text
        // Longest first avoids consuming "play" for "p" in a search like "p play".
        val terms = if (' ' in text) text.split(boundary).filter(String::isNotEmpty)
            .sortedByDescending(String::length).toTypedArray() else emptyArray()

        fun rank(entry: Entry): Int {
            if (text.isEmpty()) return 0
            if (entry.key == text) return 0
            if (entry.label == text) return 1
            if (compact.isEmpty()) return if (text in entry.label) 8 else MISS
            if (identifier) return when {
                entry.key.startsWith(text) -> 2
                text in entry.key -> 3
                text in entry.label -> 8
                else -> MISS
            }
            if (compact == entry.compact) return 2
            if (entry.label.startsWith(text) || entry.compact.startsWith(compact)) return 4
            if (compact in entry.words) return 5
            if (entry.words.any { it.startsWith(compact) } || matchesTerms(entry.words)) return 6
            if (compact.length >= 2 && entry.initials.startsWith(compact)) return 7
            if (text in entry.label || compact in entry.compact) return 8
            if (text.length >= 3 && text in entry.key) return 9
            if (compact.length !in 3..48 || terms.isNotEmpty()) return MISS
            if (oneEdit(entry.compact) || entry.words.any { oneEdit(it) }) return 10
            if (entry.compact.length <= 4 * compact.length &&
                AppMatcher.isSubsequence(compact, entry.compact)) return 11
            return MISS
        }

        /** Each typed prefix must match a different word. Avoid allocating sets per app. */
        private fun matchesTerms(words: Array<String>): Boolean {
            if (terms.size < 2 || terms.size > words.size) return false
            var used = 0L
            for (term in terms) {
                val before = used
                for (i in 0 until minOf(words.size, Long.SIZE_BITS)) {
                    val bit = 1L shl i
                    if (used and bit == 0L && words[i].startsWith(term)) {
                        used = used or bit
                        break
                    }
                }
                if (before == used) return false
            }
            return true
        }

        /** A single transposition, substitution or missing/extra character in a prefix. */
        private fun oneEdit(target: String): Boolean {
            val n = compact.length
            if (target.length < n - 1) return false
            var i = 0
            while (i < n && i < target.length && compact[i] == target[i]) i++
            if (i == n) return true
            if (i + 1 < n && i + 1 < target.length &&
                compact[i] == target[i + 1] && compact[i + 1] == target[i] &&
                target.regionMatches(i + 2, compact, i + 2, n - i - 2)) return true
            if (n < 4) return false
            val rest = n - i - 1
            return target.regionMatches(i, compact, i + 1, rest) ||
                target.regionMatches(i + 1, compact, i + 1, rest) ||
                target.regionMatches(i + 1, compact, i, rest + 1)
        }
    }

    /** Keep only the best few rows. Equal scores retain pin order, then catalog order. */
    fun ranked(favorites: List<App>, query: String, limit: Int = 6): List<App> {
        val count = minOf(limit, visible.size)
        if (count <= 0 || query.length > 256 || query.any(Char::isISOControl)) return emptyList()
        val q = Query(query)
        if (q.compact.isEmpty() && query.isNotBlank() &&
            q.text.none { it.isSurrogate() || it.category == CharCategory.OTHER_SYMBOL }) return emptyList()
        val results = ArrayList<App>(count)
        val scores = IntArray(count)
        val pinned = HashSet<String>(favorites.size)

        fun offer(entry: Entry) {
            val score = q.rank(entry)
            if (score == MISS || (results.size == count && score >= scores.last())) return
            if (results.size == count) results.removeAt(count - 1)
            var slot = results.size
            while (slot > 0 && scores[slot - 1] > score) {
                scores[slot] = scores[slot - 1]
                slot--
            }
            scores[slot] = score
            results.add(slot, entry.app)
        }

        for (pin in favorites) {
            val row = visible[pin.packageName] ?: continue
            if (pinned.add(pin.packageName)) offer(row)
            if (results.size == count && scores.last() == 0) return results
        }
        for (row in visible.values) {
            if (row.app.packageName !in pinned) offer(row)
            if (results.size == count && scores.last() == 0) break
        }
        return results
    }

    companion object {
        private const val MISS = Int.MAX_VALUE
        private val boundary = Regex("""[^\p{L}\p{N}]+""")
        private val camel = Regex("""(?<=[\p{Ll}\p{N}])(?=\p{Lu})|(?<=\p{Lu})(?=\p{Lu}\p{Ll})""")

        fun ranked(index: VisibleAppIndex, favorites: List<App>, query: String, limit: Int = 6): List<App> =
            index.suggestions.ranked(favorites, query, limit)
    }
}
