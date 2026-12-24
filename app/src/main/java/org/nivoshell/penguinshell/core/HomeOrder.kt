// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.core

/** Order of everything on the touch home after placing it by hand: apps, groups, widgets and controls. */
object HomeOrder {
    private const val MAX = 120
    private const val MAX_ID = 255
    private val ID = Regex("[A-Za-z0-9@/._\$-]+")

    /** Stored text or user input to its clean form, or null if an identifier is not valid. */
    fun parse(value: String): String? {
        val text = value.trim()
        if (text.isEmpty() || text.equals("none", true)) return ""
        val ids = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return if (ids.size > MAX || ids.any { it.length > MAX_ID || !ID.matches(it) }) null else ids.joinToString(",")
    }

    /** What nobody has placed yet goes last, in its usual order. What is not here now is skipped. */
    fun arrange(ids: List<String>, stored: String): List<String> {
        if (stored.isEmpty()) return ids
        val place = HashMap<String, Int>()
        stored.split(',').forEach { place.putIfAbsent(it, place.size) }
        return ids.sortedBy { place[it] ?: Int.MAX_VALUE }
    }

    /** Remember the new order of [ids] without losing the place of something that is away for now. */
    fun merge(stored: String, ids: List<String>): String {
        val here = ids.toSet()
        val old = stored.split(',').filter { it.isNotEmpty() }
        val next = ids.iterator()
        val out = ArrayList<String>()
        for (id in old) if (id !in here) out += id else if (next.hasNext()) out += next.next()
        while (next.hasNext()) out += next.next()
        return out.takeLast(MAX).joinToString(",")
    }

    /** A group with a new name stays where it was. */
    fun rename(stored: String, old: String, new: String): String =
        stored.split(',').filter { it.isNotEmpty() && it != new }.joinToString(",") { if (it == old) new else it }
}
