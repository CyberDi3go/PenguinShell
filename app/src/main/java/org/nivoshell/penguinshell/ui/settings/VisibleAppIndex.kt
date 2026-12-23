// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.core.AppKey
import org.nivoshell.penguinshell.core.AppMatcher.App
import java.util.Locale

/** Snapshot of the launcher's visible apps, already ordered and unique by package. */
internal class VisibleAppIndex(val apps: List<App>) {
    // Reuse parsed labels across openings but never retain a previous catalog or a query.
    val suggestions by lazy { MobileSuggestions(this) }

    private val byPackage = apps.associateBy { it.packageName }
    private val labels = apps.associate { it.packageName to it.normalized }
    private val repeated = labels.values.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    private val byName = apps.filterNot(::duplicate).associateBy { it.label.lowercase(Locale.ROOT) }
    private val words = labels.mapValues { (_, text) -> text.split(boundary) }

    operator fun contains(app: App) = byPackage[app.packageName] == app

    fun duplicate(app: App) = labels.getValue(app.packageName) in repeated

    fun favorite(key: String): App? = byPackage[key] ?:
        if (AppKey.isValid(key)) null else byName[key.lowercase(Locale.ROOT)]

    // A pin made by touching an icon follows its package, activity and profile,
    // including across label/language changes. Old, unambiguous text pins still work.
    fun toggleMobile(app: App, keys: List<String>): List<String> {
        val remaining = keys.filterNot { favorite(it) == app }
        if (remaining.size != keys.size) return remaining
        val id = app.packageName
        if (byPackage[id] != app || keys.size >= FavoriteValidator.MAX_COUNT ||
            id.length > 200 || !AppKey.isValid(id)) return keys
        return keys + id
    }

    /** Preserve readable names when they resolve to this app. A label with
     * unsupported punctuation, a namesake or a package collision uses its ID. */
    fun pinKey(app: App, keys: List<String>): String? {
        val label = app.label.trim()
        if (favorite(label) == app && FavoriteValidator.error(label, keys) == null) return label
        return app.packageName.takeIf { byPackage[it] == app && FavoriteValidator.error(it, keys) == null }
    }

    fun toggle(app: App, keys: List<String>): List<String> {
        val unpinned = keys.filterNot { favorite(it) == app }
        if (unpinned.size != keys.size) return unpinned
        return pinKey(app, keys)?.let { keys + it } ?: keys
    }

    fun favorites(keys: List<String>): List<App> =
        keys.mapNotNull(::favorite).distinctBy { it.packageName }

    private fun literal(app: App, normalized: String): Boolean =
        normalized in labels.getValue(app.packageName) ||
            ('.' in normalized && app.packageName.contains(normalized, ignoreCase = true))

    /** Keep catalog order. Word prefixes can suggest a long label in either order,
     * but punctuation and package fragments always require a literal match. */
    fun matching(normalized: String): List<App> {
        if (normalized.isEmpty()) return apps
        val terms = if (' ' in normalized && normalized.all { it.isLetterOrDigit() || it == ' ' }) {
            normalized.split(spaces).distinct().takeIf { it.size >= 2 && it.none(String::isEmpty) }
        } else null
        return apps.filter { app ->
            if (literal(app, normalized)) true
            else if (terms == null) false
            else {
                val parts = words.getValue(app.packageName)
                terms.size <= parts.size && terms.all { term -> parts.any { it.startsWith(term) } }
            }
        }
    }

    fun favoritesFirst(normalized: String, keys: List<String>): List<App> {
        val matches = matching(normalized)
        if (keys.isEmpty() || matches.size < 2) return matches
        val first = favorites(keys).filter { it in matches }
        return if (first.isEmpty()) matches else first + matches.filterNot { it in first }
    }

    // Only a unique literal match opens implicitly. Reordered prefixes need an
    // explicit selection with a tap, mouse or arrow key.
    fun forEnter(input: String): App? {
        if (!AppMatcher.isPlainName(input) || input.none { it.isLetterOrDigit() }) return null
        val normalized = AppMatcher.norm(input)
        return matching(normalized).singleOrNull()?.takeIf { literal(it, normalized) }
    }

    private companion object {
        val boundary = Regex("""[^\p{L}\p{N}]+""")
        val spaces = Regex(""" +""")
    }
}

/** Explicit keyboard selection follows the package even if favorites reorder the list. */
internal data class SearchChoice(val input: String, val packageName: String) {
    companion object {
        fun move(input: String, rows: List<App>, current: SearchChoice?, down: Boolean): SearchChoice? {
            if (rows.isEmpty()) return null
            val index = if (current != null && current.input == input) rows.indexOfFirst { it.packageName == current.packageName } else -1
            val next = when {
                index < 0 -> if (down) 0 else rows.lastIndex
                down -> (index + 1).coerceAtMost(rows.lastIndex)
                else -> (index - 1).coerceAtLeast(0)
            }
            return SearchChoice(input, rows[next].packageName)
        }
    }

    fun resolve(text: String, rows: List<App>): App? =
        if (input == text) rows.firstOrNull { it.packageName == packageName } else null
}
