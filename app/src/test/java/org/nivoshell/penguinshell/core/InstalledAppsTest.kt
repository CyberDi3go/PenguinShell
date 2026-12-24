// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.core

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.core.AppMatcher.App

class InstalledAppsTest {
    @Test fun emptyRetriesSoonerAndAnUnchangedListKeepsItsPreparedNames() {
        var time = 0L
        var loads = 0
        val cache = InstalledApps({ time }) {
            loads++
            if (loads == 1) emptyList() else listOf(App("Correo", "app.mail"))
        }
        assertTrue(cache.read().isEmpty())
        time = 2_000
        assertTrue(cache.read().isEmpty())
        time++
        val original = cache.read().single()
        time += 30_000
        assertSame(original, cache.read().single())
        assertEquals(2, loads)
        time++
        assertSame(original, cache.read().single())
        cache.invalidate()
        assertSame(original, cache.read().single())
        assertEquals(4, loads)
    }

    @Test fun parallelUsersShareOneEnumeration() {
        val workers = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        val loads = AtomicInteger()
        val cache = InstalledApps {
            loads.incrementAndGet()
            listOf(App("Cámara", "app.camera"))
        }
        try {
            val requests = List(8) {
                workers.submit<App> { start.await(); cache.read().single() }
            }
            start.countDown()
            val apps = requests.map { it.get(10, TimeUnit.SECONDS) }
            assertTrue(apps.all { it === apps.first() })
            assertEquals(1, loads.get())
        } finally {
            workers.shutdownNow()
        }
    }

    @Test fun aPackageChangeDuringEnumerationIsNotLost() {
        var calls = 0
        lateinit var cache: InstalledApps
        cache = InstalledApps {
            calls++
            if (calls == 1) cache.invalidate()
            listOf(App("Versión $calls", "app.mail"))
        }
        cache.read()
        assertEquals("Versión 2", cache.read().single().label)
        assertEquals("Versión 2", cache.read().single().label)
        assertEquals(2, calls)
    }
}
