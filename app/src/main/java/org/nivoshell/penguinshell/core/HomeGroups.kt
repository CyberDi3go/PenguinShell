// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.core

import java.text.Normalizer
import java.util.Locale

/** Which app groups have a ball on Home. The apps of each group live in [AppTags]. */
object HomeGroups {
    const val MAX = 12

    /** Stored text or user input to its clean form, or null if a name is not valid. */
    fun parse(value: String): String? {
        val text = value.trim()
        if (text.isEmpty() || text.equals("none", true)) return ""
        val names = text.split(',').map { AppTags.normName(it) ?: return null }.distinct()
        return if (names.size > MAX) null else names.joinToString(",")
    }

    fun names(stored: String): List<String> = parse(stored)?.takeIf { it.isNotEmpty() }?.split(',').orEmpty()

    fun add(stored: String, name: String): String {
        val now = names(stored)
        return if (name in now || now.size >= MAX) stored else (now + name).joinToString(",")
    }

    fun remove(stored: String, name: String): String = names(stored).filter { it != name }.joinToString(",")

    /** "Mi Trabajo" becomes "mi-trabajo", a name that the terminal can also use. */
    fun slug(title: String): String? {
        val plain = Normalizer.normalize(title.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("""\p{M}+"""), "")
            .replace(Regex("[^a-z0-9_]+"), "-").trim('-', '_').take(24).trimEnd('-', '_')
        return AppTags.normName(plain)
    }

    fun title(name: String): String = name.replace('-', ' ').replace('_', ' ')
        .replaceFirstChar { it.titlecase(Locale.ROOT) }
}
