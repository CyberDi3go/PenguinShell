// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.core.AppMatcher.App

class MobileCatalogTest {
    private val catalog = MobileCatalog<Int>()
    private val apps = linkedMapOf("org.one" to 1, "org.one@9" to 2, "org.one/org.one.Edit" to 3, "org.two" to 4)

    @Test fun oneQueueStartsWithFavoritesAndRespectsTheByteBudget() {
        for (count in listOf(0, 1, 12, 45, 93, 300, 2048)) {
            val list = List(count) { App("App $it", "org.app$it") }
            val pins = list.takeLast(12).reversed()
            for (low in listOf(true, false)) for (dpi in listOf(160, 420, 640)) {
                val plan = MobileIconPlan(list, pins + pins, dpi, low)
                assertEquals(count, plan.edges.size)
                assertEquals(pins.map { it.packageName }, plan.edges.keys.take(pins.size))
                val bytes = plan.edges.values.sumOf { it * it * 4 }
                assertTrue(bytes <= (if (low) 5 else 12) * 1024 * 1024)
                assertTrue(plan.initialEdge * plan.initialEdge * 4 * count <= 512 * 1024)
                assertTrue(plan.pins.all { plan.edges[it] == minOf(256, dpi / 2) })
            }
        }
    }

    @Test fun aFullHomeStaysWithinTheBudgetAndGrowsInSteps() {
        val list = List(300) { App("App $it", "org.app$it") }
        for (low in listOf(true, false)) for (dpi in listOf(160, 320, 480, 640)) {
            var before = Int.MAX_VALUE
            for (count in 0..FavoriteValidator.MAX_COUNT) {
                val plan = MobileIconPlan(list, list.take(count), dpi, low)
                assertEquals(count, plan.pins.size)
                assertTrue(plan.edges.values.sumOf { it * it * 4 } <= (if (low) 5 else 12) * 1024 * 1024)
                if (count == 0) continue
                val edge = plan.edges.getValue(list[0].packageName)
                assertTrue("$edge px", edge <= before && edge >= minOf(96, dpi / 2))
                if (count % 12 != 1) assertEquals(before, edge)
                // Home never looks worse than the drawer.
                assertTrue(edge >= plan.edges.getValue(list.last().packageName))
                before = edge
            }
        }
    }

    @Test fun warmReopenAndPinChangesKeepAllUnaffectedTextures() {
        val list = List(200) { App("App $it", "org.app$it") }
        fun prepare(pin: App): List<String> {
            val plan = MobileIconPlan(list, listOf(pin), 480, true)
            catalog.prepare(plan.edges.keys, "style", plan.edges)
            return plan.edges.keys.filter { catalog[it] == null }
        }
        val pending = prepare(list.last())
        assertTrue(catalog.publish(catalog.revision, pending.associateWith { it.hashCode() }))
        assertTrue(prepare(list.last()).isEmpty())
        assertEquals(listOf(list.first().packageName, list.last().packageName), prepare(list.first()))
        assertEquals("org.app2".hashCode(), catalog.current("org.app2", "style"))
        assertNull(catalog.current("org.app2", "different"))
        assertFalse(catalog.publish(catalog.revision, mapOf("org.absent" to 4)))
    }

    @Test fun earlyLabelsRespectVisibleNamesAndWorkProfiles() {
        val personal = MobileInitial.of(App("  📎 Ágora", "org.notes"))
        val work = MobileInitial.of(App("Ágora (work)", "org.notes@5"))
        assertEquals("Á", personal.letter)
        assertEquals(personal.letter, work.letter)
        assertFalse(personal.work)
        assertTrue(work.work)
        assertEquals("N", MobileInitial.of(App("⭐", "org.notes")).letter)
        assertEquals("5", MobileInitial.of(App("5 fotos", "org.gallery")).letter)
        assertEquals("音", MobileInitial.of(App("音楽", "org.music")).letter)
        assertEquals(personal, MobileInitial.of(App("Ágora", "org.notes")))
    }

    @Test fun packageChangeNeverReusesWorkOrActivityIconsAndRejectsLateBatch() {
        catalog.prepare(apps.keys, "dark")
        val version = catalog.revision
        assertTrue(catalog.publish(version, apps))
        assertEquals(2, catalog["org.one@9"])
        catalog.invalidate(listOf("org.one"))
        assertFalse(catalog.publish(version, apps))
        for (id in apps.keys.take(3)) assertNull(catalog[id])
        assertEquals(4, catalog["org.two"])
    }

    @Test fun reorderingKeepsArtworkAndHidingOrStyleChangesDropIt() {
        catalog.prepare(apps.keys, 1)
        catalog.publish(catalog.revision, apps)
        catalog.prepare(apps.keys.reversed().toSet(), 1)
        apps.forEach { (id, icon) -> assertEquals(icon, catalog[id]) }
        catalog.prepare(setOf("org.one"), 1)
        assertEquals(1, catalog["org.one"])
        assertNull(catalog["org.two"])
        catalog.prepare(apps.keys, 2)
        assertNull(catalog["org.one"])
        catalog.publish(catalog.revision, apps)
        catalog.invalidate(null)
        apps.keys.forEach { assertNull(catalog[it]) }
    }
}
