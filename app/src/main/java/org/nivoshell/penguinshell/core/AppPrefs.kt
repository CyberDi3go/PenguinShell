/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/** 1.2.13: apps ocultas y uso local (solo en el móvil, nunca sale de él). Lógica pura. */
object AppPrefs {
    const val MAX_HIDDEN = 500
    const val MAX_USAGE = 300
    const val MAX_COUNT = 1_000_000

    val SORT_MODES = listOf("name", "recent", "frequent")

    data class Usage(val count: Int, val last: Long)

    fun sanitizeHidden(list: Collection<String>): List<String> =
        list.map { it.trim() }.filter { AppKey.isValid(it) }.distinct().take(MAX_HIDDEN)

    fun sanitizeUsage(map: Map<String, Usage>): LinkedHashMap<String, Usage> {
        val out = LinkedHashMap<String, Usage>()
        map.entries.asSequence()
            .filter { AppKey.isValid(it.key) && it.value.count > 0 && it.value.last >= 0 }
            .sortedByDescending { it.value.last }
            .take(MAX_USAGE)
            .forEach { out[it.key] = Usage(minOf(it.value.count, MAX_COUNT), it.value.last) }
        return out
    }

    /** Suma un uso; si hay demasiadas apps guardadas, olvida la usada hace más tiempo. */
    fun record(usage: MutableMap<String, Usage>, key: String, now: Long) {
        if (!AppKey.isValid(key)) return
        val old = usage[key]
        usage[key] = Usage(minOf((old?.count ?: 0) + 1, MAX_COUNT), now)
        while (usage.size > MAX_USAGE) {
            val oldest = usage.minByOrNull { it.value.last }?.key ?: break
            usage.remove(oldest)
        }
    }

    /** Las apps que más se abren últimamente. Un uso cuenta la mitad cada semana que pasa. */
    fun handy(usage: Map<String, Usage>, now: Long, limit: Int, wanted: (String) -> Boolean): List<String> =
        usage.entries.asSequence().filter { it.value.count > 1 && wanted(it.key) }
            .sortedByDescending { (_, use) -> use.count * Math.pow(.5, (now - use.last).coerceAtLeast(0) / WEEK_MS) }
            .take(limit).map { it.key }.toList()

    private const val WEEK_MS = 7 * 24 * 3_600_000.0

    /** Orden de la lista: por nombre, por uso reciente o por veces usada (a igualdad, nombre). */
    fun <T> sort(items: List<T>, mode: String, usage: Map<String, Usage>, key: (T) -> String, label: (T) -> String): List<T> {
        val byName = compareBy<T> { label(it).lowercase() }
        return when (mode) {
            "recent" -> items.sortedWith(compareByDescending<T> { usage[key(it)]?.last ?: -1L }.then(byName))
            "frequent" -> items.sortedWith(
                compareByDescending<T> { usage[key(it)]?.count ?: 0 }
                    .thenByDescending { usage[key(it)]?.last ?: -1L }
                    .then(byName),
            )
            else -> items.sortedWith(byName)
        }
    }
}
