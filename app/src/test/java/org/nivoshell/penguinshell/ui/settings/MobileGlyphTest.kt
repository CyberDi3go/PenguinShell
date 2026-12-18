// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileGlyphTest {
    private val color = 0xff25d366.toInt()
    private val black = 0xff000000.toInt()
    private fun logo(ink: Int) = IntArray(32 * 32) { i ->
        if (i / 32 in 6..25 && i % 32 in 6..25) ink else 0
    }

    @Test fun paddedPlatesFillTheDiscAtSeveralCacheResolutions() {
        for (edge in listOf(32, 63, 96, 140, 256)) {
            val plate = IntArray(edge * edge) { i ->
                val x = (2 * (i % edge) + 1 - edge).toFloat() / edge
                val y = (2 * (i / edge) + 1 - edge).toFloat() / edge
                when {
                    x * x + y * y < .09f -> -1
                    x * x * x * x + y * y * y * y < .4096f -> color
                    else -> 0x18212223
                }
            }
            val scale = MobileGlyph.plateScale(plate, edge)
            assertTrue("Unexpected scale $scale at $edge", scale in 1.24f..1.4f)
        }
    }

    @Test fun neverMagnifiesLooseGlyphsHolesOrWideWordmarks() {
        val padded = logo(color)
        assertEquals(1f, MobileGlyph.plateScale(padded, 32), 0f)
        padded[16 * 32 + 16] = 0
        assertEquals(1f, MobileGlyph.plateScale(padded, 32), 0f)
        val stripe = IntArray(32 * 32) { i ->
            when {
                i / 32 !in 6..25 -> 0
                i % 32 in 14..17 -> -1
                else -> color
            }
        }
        assertEquals(1f, MobileGlyph.plateScale(stripe, 32), 0f)
        assertEquals(1f, MobileGlyph.plateScale(IntArray(1024) { color }, 32), 0f)
        assertEquals(1f, MobileGlyph.plateScale(IntArray(4), 2), 0f)
    }

    @Test fun preservesReadableColorOrUsesThePublishersMonochromeLayer() {
        assertEquals(MobileGlyph.Original, MobileGlyph.classify(logo(color), 32, false))
        assertEquals(MobileGlyph.Silhouette, MobileGlyph.classify(logo(-1), 32, false))
        assertEquals(MobileGlyph.Silhouette, MobileGlyph.classify(logo(black), 32, true))
        assertEquals(MobileGlyph.Complete, MobileGlyph.classify(logo(black), 32, false))
    }

    @Test fun keepsTheWholeIconForOpaquePlatesEmptyAndClippedLayers() {
        for (mono in listOf(false, true)) {
            assertEquals(MobileGlyph.Complete, MobileGlyph.classify(IntArray(1024) { color }, 32, mono))
            assertEquals(MobileGlyph.Complete, MobileGlyph.classify(IntArray(1024), 32, mono))
            assertEquals(MobileGlyph.Complete, MobileGlyph.classify(IntArray(1024) {
                if (it / 32 < 5) color else 0
            }, 32, mono))
            assertEquals(MobileGlyph.Complete, MobileGlyph.classify(IntArray(1024) {
                if (it == 540) color else 0
            }, 32, mono))
        }
    }

    @Test fun contrastOnBlackPreservesAnAlreadyBrightHue() {
        assertEquals(color, MobileGlyph.tint(color))
        val blue = MobileGlyph.tint(0xff001188.toInt())
        assertTrue((blue and 255) > ((blue ushr 16) and 255))
        assertTrue(((blue ushr 8) and 255) > 85)
        assertEquals(MobileGlyph.tint(null), MobileGlyph.tint(black))
        assertEquals(MobileGlyph.tint(null), MobileGlyph.tint(0x00550077))
    }

    @Test fun discPreservesTheHueAndIgnoresTransparentBorders() {
        val opaque = 0xff2e7af2.toInt()
        val padded = logo(opaque)
        for (i in padded.indices) if (padded[i] == 0) padded[i] = 0x00ff0055
        assertEquals(opaque, MobileGlyph.artColor(padded, 32))
        val background = MobileGlyph.disc(opaque)
        assertEquals(255, background ushr 24)
        assertTrue((background and 255) > ((background ushr 16) and 255))
        assertEquals(255, MobileGlyph.disc(MobileGlyph.artColor(IntArray(1024), 32)) ushr 24)
    }

    @Test fun singleColorSymbolsHaveContrastingOpaqueBackgrounds() {
        fun light(c: Int): Double {
            fun channel(shift: Int): Double {
                val v = ((c ushr shift) and 255) / 255.0
                return if (v <= .04045) v / 12.92 else Math.pow((v + .055) / 1.055, 2.4)
            }
            return .2126 * channel(16) + .7152 * channel(8) + .0722 * channel(0)
        }
        for (r in 0..255 step 17) for (g in 0..255 step 17) for (b in 0..255 step 17) {
            val art = black or (r shl 16) or (g shl 8) or b
            val disc = MobileGlyph.disc(art)
            val a = light(art)
            val d = light(disc)
            assertEquals(255, disc ushr 24)
            assertTrue((maxOf(a, d) + .05) / (minOf(a, d) + .05) >= 3.0)
        }
    }
}
