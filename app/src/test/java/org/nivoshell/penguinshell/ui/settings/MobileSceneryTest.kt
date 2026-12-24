// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class MobileSceneryTest {
    @Test fun persistedScenesKeepTheirIdsWithoutTakingOverOlderChoices() {
        assertEquals(10, MobileScene.Mist.source)
        assertEquals(11, MobileScene.Dunes.source)
        assertEquals(12, MobileScene.Orbit.source)
        assertEquals(13, MobileScene.Aurora.source)
        for (scene in MobileScene.entries) {
            assertSame(scene, MobileScene.from(scene.source))
            assertEquals(scene.source, MobilePhoto.source(scene.source, true))
            assertEquals(scene.source, MobilePhoto.source(scene.source, false))
        }
        for (n in -1..9) assertNull(MobileScene.from(n))
        assertEquals(MobilePhoto.BLACK, MobilePhoto.source(14, true))
    }

    @Test fun lightsTravelSlowlyWithoutLeavingTheViewportOrJumpingAtTheSeam() {
        assertTrue(AuroraDrift.STEP_MS >= 100L)
        val lights = listOf(AuroraDrift::teal, AuroraDrift::violet, AuroraDrift::blue)
        for (light in lights) {
            val origin = light(AuroraDrift.phase(0))
            var previous = origin
            var moved = false
            for (ms in AuroraDrift.STEP_MS..AuroraDrift.PERIOD_MS step AuroraDrift.STEP_MS) {
                val point = light(AuroraDrift.phase(ms))
                assertTrue(point.x in 0f..1f && point.y in 0f..1f)
                assertTrue(abs(point.x - previous.x) <= .0025f)
                assertTrue(abs(point.y - previous.y) <= .0025f)
                moved = moved || abs(point.x - origin.x) > .10f
                previous = point
            }
            assertTrue(moved)
            assertEquals(origin, previous)
        }
    }

    @Test fun searchForAnAnimatedWallpaperSelectsMobileSettings() {
        for (query in listOf("luces", "fondo dinámico", "niebla", "dunas", "aurora móvil")) {
            assertEquals(query, StudioSection.Wallpaper,
                StudioSearch.results(query, full = true, desktop = null).single().section)
        }
        // It is also one of the ways of moving.
        assertEquals(listOf(StudioSection.Wallpaper, StudioSection.Motion),
            StudioSearch.results("órbita", full = true, desktop = null).map { it.section })
    }
}
