// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.core.AppKey
import org.nivoshell.penguinshell.core.AppMatcher.App
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** One texture per activity and profile, shared by Home, search and the drawer. */
internal class MobileIconPlan(apps: List<App>, priority: List<App>, dpi: Int, lowRam: Boolean) {
    val pins = priority.take(FavoriteValidator.MAX_COUNT).mapTo(linkedSetOf()) { it.packageName }
    val edges: Map<String, Int>
    val initialEdge: Int

    init {
        val ids = apps.mapTo(linkedSetOf()) { it.packageName }
        pins.retainAll(ids)
        val pixels = (if (lowRam) 5 else 12) * 1024 * 1024 / 4
        // Reserve pin slots a dozen at a time. Changing one favorite should not
        // flush the rest of the drawer just because its size bucket changed.
        val slots = (pins.size + SLOTS - 1).coerceAtLeast(SLOTS) / SLOTS * SLOTS
        val full = (80f * dpi / 160f).roundToInt().coerceIn(1, 256)
        // A crowded Home draws smaller icons. Its textures leave room for the drawer.
        val large = if (slots == SLOTS) full
            else minOf(full, sqrt(.6 * pixels / slots).toInt() / 8 * 8)
        val reserved = minOf(slots, ids.size)
        val spare = pixels - large * large * reserved
        val available = sqrt(spare.toDouble() / (ids.size - reserved).coerceAtLeast(1)).toInt()
        val small = when {
            available >= large -> large
            available < 16 -> available.coerceAtLeast(1)
            else -> available / 8 * 8
        }
        edges = buildMap {
            for (id in pins) put(id, large)
            for (id in ids) if (id !in pins) put(id, small)
        }
        // Even if opened immediately, temporary letters use at most 512 KiB.
        initialEdge = sqrt(512.0 * 1024 / 4 / ids.size.coerceAtLeast(1)).toInt().coerceIn(1, 40)
    }

    private companion object { const val SLOTS = 12 }
}

internal data class MobileInitial(val letter: String, val color: Int, val work: Boolean) {
    companion object {
        private val colors = intArrayOf(
            0xff14604e.toInt(), 0xff384b8b.toInt(), 0xff764166.toInt(), 0xff326487.toInt(),
            0xff624890.toInt(), 0xff85522a.toInt(), 0xff954348.toInt(), 0xff206475.toInt()
        )

        fun of(app: App): MobileInitial {
            val id = app.packageName
            val label = app.label.removeSuffix(AppKey.WORK_SUFFIX)
            var i = 0
            while (i < label.length && !Character.isLetterOrDigit(label.codePointAt(i))) {
                i += Character.charCount(label.codePointAt(i))
            }
            val first = if (i < label.length) label.codePointAt(i)
                else id.substringBefore('@').substringAfterLast('.').firstOrNull()?.code ?: '?'.code
            val letter = String(Character.toChars(Character.toUpperCase(first)))
            return MobileInitial(letter, colors[(id.hashCode() and Int.MAX_VALUE) % colors.size], '@' in id)
        }
    }
}

/**
 * Main-thread cache for all launcher surfaces. Keys include the activity and
 * the Android profile. Evict every variant on a package event, including while
 * the scene is paused. Never publish a stale asynchronous batch afterwards.
 */
internal class MobileCatalog<T : Any> {
    private val ready = HashMap<String, T>()
    private var style: Any? = null
    private var sizes: Map<String, Int> = emptyMap()
    private var allowed: Set<String> = emptySet()
    var revision = 0L
        private set

    fun invalidate(packages: Collection<String>?) {
        revision++
        if (packages.isNullOrEmpty()) ready.clear()
        else {
            val changed = packages.toHashSet()
            ready.keys.removeAll { key -> AppKey.parse(key)?.pkg in changed }
        }
    }

    fun prepare(ids: Set<String>, appearance: Any, edges: Map<String, Int> = emptyMap()) {
        revision++
        if (appearance != style) {
            ready.clear()
            style = appearance
        } else ready.keys.removeAll { it !in ids || sizes[it] != edges[it] }
        sizes = edges
        allowed = ids
    }

    operator fun get(id: String): T? = ready[id]

    // A favorite can change size before LaunchedEffect has pruned the old plan.
    fun current(id: String, appearance: Any, edge: Int? = null): T? =
        if (appearance == style && (edge == null || sizes[id] == edge)) ready[id] else null

    fun publish(generation: Long, batch: Map<String, T>): Boolean {
        if (revision != generation || batch.isEmpty() || !allowed.containsAll(batch.keys)) return false
        ready.putAll(batch)
        return true
    }
}
