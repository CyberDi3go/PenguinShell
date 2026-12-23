// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.core.AppMatcher.App

class MobileArtworkTest {
    private val apps = List(500) { App("App $it", "org.app$it") }
    private val edges = apps.associate { it.packageName to 64 }
    private val cache = MobileCatalog<Int>().apply { prepare(edges.keys, "dark", edges) }

    @Test fun coldSearchCreatesFivePlaceholdersAndIgnoresUnrelatedUpdates() {
        var letters = 0
        val art = MobileArtwork(cache, "dark", edges) { letters++; -1 }
        var invalidations = 0
        val observer = SnapshotStateObserver { it() }
        observer.start()
        try {
            observer.observeReads(this, { invalidations++ }) {
                for (app in apps.take(5)) assertEquals(-1, art[app])
            }
            assertEquals(5, letters)
            art.publish(cache.revision, mapOf("org.app200" to 200))
            Snapshot.sendApplyNotifications()
            assertEquals(0, invalidations)
            art.publish(cache.revision, mapOf("org.app3" to 3))
            Snapshot.sendApplyNotifications()
            assertEquals(1, invalidations)
            assertEquals(3, art[apps[3]])
            assertEquals(200, art[apps[200]])
            assertEquals(-1, art[apps[4]])
            assertEquals(5, letters)
        } finally {
            observer.stop()
            observer.clear()
        }
    }

    @Test fun staleBatchCannotReplaceNewArtworkAndSizeIsCheckedBeforePrepare() {
        val old = cache.revision
        val app = apps.first()
        val art = MobileArtwork(cache, "dark", edges) { -1 }
        art.publish(old, mapOf(app.packageName to 1))
        val larger = edges + (app.packageName to 192)
        val pin = MobileArtwork(cache, "dark", larger) { -2 }
        assertEquals(-2, pin[app])
        cache.prepare(larger.keys, "dark", larger)
        art.publish(old, mapOf(app.packageName to 2))
        assertNull(pin.ready(app))
        pin.publish(cache.revision, mapOf(app.packageName to 3))
        assertEquals(3, pin[app])
        cache.invalidate(listOf(app.packageName))
        assertNull(pin.ready(app))
    }
}
