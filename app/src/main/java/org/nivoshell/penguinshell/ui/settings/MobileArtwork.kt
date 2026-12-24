// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import org.nivoshell.penguinshell.core.AppMatcher.App

/**
 * A single catalog generation, confined to the main thread. A cold search
 * usually asks for five images. Only missing images that are actually shown
 * need Compose state or a temporary letter. There is no second bitmap cache.
 *
 * A row reads [get] during composition or AndroidView.update. Publishing a batch
 * wakes just the readers of those keys. Late results must first pass the same
 * ticket check as the shared catalog, even after an app was hidden or removed.
 */
internal class MobileArtwork<T : Any>(
    private val cache: MobileCatalog<T>,
    private val style: Any,
    private val edges: Map<String, Int>,
    private val placeholder: (App) -> T,
) {
    private val waiting = HashMap<String, MutableState<T>>()

    fun ready(app: App): T? {
        val key = app.packageName
        val edge = edges[key] ?: return null
        return cache.current(key, style, edge)
    }

    operator fun get(app: App): T {
        val image = ready(app)
        if (image != null) return image
        return waiting.getOrPut(app.packageName) { mutableStateOf(placeholder(app)) }.value
    }

    fun publish(ticket: Long, batch: Map<String, T>) {
        if (!cache.publish(ticket, batch) || waiting.isEmpty()) return
        if (batch.keys.none { it in waiting }) return
        // A fast loader can finish in the same frame that created a placeholder.
        // Publish the visible part atomically, even before the next global frame.
        Snapshot.withMutableSnapshot {
            for ((key, image) in batch) waiting.remove(key)?.value = image
        }
    }
}
