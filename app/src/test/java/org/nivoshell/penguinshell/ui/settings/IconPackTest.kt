// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test

class IconPackTest {
    private val tint = 0xff83efd3.toInt()

    private fun art(edge: Int, color: (Double) -> Int) = IntArray(edge * edge) { i ->
        val x = i % edge + .5 - edge / 2.0
        val y = i / edge + .5 - edge / 2.0
        color(Math.hypot(x, y) / (edge / 2.0))
    }
    private fun light(c: Int) = (c ushr 16 and 255) + (c ushr 8 and 255) + (c and 255)

    @Test fun componentsAreNormalizedAndMalformedRowsAreSkipped() {
        assertEquals("org.example/org.example.Main", AppFilter.component("ComponentInfo{org.example/org.example.Main}"))
        assertEquals("org.example/org.example.Main", AppFilter.component(" ComponentInfo{org.example/.Main} "))
        for (bad in listOf(null, "", ":LAUNCHER_ACTION_APP_DRAWER", "ComponentInfo{}", "ComponentInfo{a}", "ComponentInfo{/b}",
            "ComponentInfo{a/}", "}{", "ComponentInfo{" + "a".repeat(500) + "/b}")) assertNull(bad, AppFilter.component(bad))
        assertEquals("mail_2", AppFilter.image("mail_2"))
        for (bad in listOf(null, "", "../mail", "@drawable/mail", "a b")) assertNull(bad, AppFilter.image(bad))
    }

    @Test fun looseSymbolsShrinkIntoTheCircleAndTilesKeepTheirSize() {
        for (edge in listOf(32, 81, 210)) {
            val square = IntArray(edge * edge) { -1 }
            assertEquals(1f, MobileGlyph.containScale(square, edge), 0f)
            // Two strokes that reach the corners would be cut by the mask.
            val cross = IntArray(edge * edge) { i ->
                val x = i % edge; val y = i / edge
                if (kotlin.math.abs(x - y) < edge / 12 || kotlin.math.abs(x + y - edge + 1) < edge / 12) -1 else 0
            }
            val scale = MobileGlyph.containScale(cross, edge)
            assertTrue("$scale", scale in .5f.. .65f)
            val dot = art(edge) { if (it < .4) -1 else 0 }
            assertEquals(1f, MobileGlyph.containScale(dot, edge), 0f)
            assertEquals(1f, MobileGlyph.containScale(IntArray(edge * edge), edge), 0f)
        }
    }

    @Test fun oneColorUsesADarkDiscForLightAndDarkTiles() {
        val edge = 96
        for ((plate, symbol) in listOf(-1 to 0xffd03020.toInt(), 0xff101010.toInt() to -1)) {
            val pixels = art(edge) { if (it < .4) symbol else plate }
            MobileGlyph.duotone(pixels, edge, tint)
            val center = pixels[edge / 2 * edge + edge / 2]
            val rim = pixels[edge / 2 * edge + 3]
            assertEquals(tint, center)
            assertEquals(MobileGlyph.shadow(tint), rim)
            assertTrue(light(center) > light(rim) * 3)
        }
    }

    @Test fun oneColorKeepsTransparencyAndHandlesFlatArtwork() {
        val edge = 64
        val loose = art(edge) { if (it < .5) 0x80ffffff.toInt() else 0 }
        MobileGlyph.duotone(loose, edge, tint)
        assertEquals(0, loose[0])
        assertEquals(0x80, loose[edge / 2 * edge + edge / 2] ushr 24)
        assertEquals(tint and 0xffffff, loose[edge / 2 * edge + edge / 2] and 0xffffff)
        val flat = IntArray(edge * edge) { 0xff335577.toInt() }
        MobileGlyph.duotone(flat, edge, tint)
        assertEquals(1, flat.distinct().size)
        assertTrue(light(flat[0]) < light(tint))
        val empty = IntArray(edge * edge)
        MobileGlyph.duotone(empty, edge, tint)
        assertTrue(empty.all { it == 0 })
    }
}
