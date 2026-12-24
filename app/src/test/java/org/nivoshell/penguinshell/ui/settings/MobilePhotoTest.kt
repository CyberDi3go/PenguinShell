// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test

class MobilePhotoTest {
    @Test fun previousTerminalLinkIsRetainedOnlyForUnmigratedSettings() {
        assertEquals(MobilePhoto.LINKED, MobilePhoto.source(-1, true))
        assertEquals(MobilePhoto.ANDROID, MobilePhoto.source(-1, false))
        assertEquals(MobilePhoto.ANDROID, MobilePhoto.source(MobilePhoto.ANDROID, true))
        for (old in listOf(false, true)) {
            for (source in 0..2) assertEquals(source, MobilePhoto.source(source, old))
            for (source in listOf(-2, 3, 42)) assertEquals(0, MobilePhoto.source(source, old))
        }
    }

    @Test fun slidersClampAndZeroReallyMeansOff() {
        assertEquals(0, MobilePhoto.blur(-1))
        assertEquals(32, MobilePhoto.blur(33))
        assertEquals(0, MobilePhoto.shade(-1))
        assertEquals(90, MobilePhoto.shade(100))
        val rgb = intArrayOf(0xff001122.toInt(), 0xffabcdef.toInt())
        val copy = rgb.clone()
        MobilePhoto.soften(copy, 2, 1, 0)
        assertArrayEquals(rgb, copy)
    }

    @Test fun samplingPreservesAspectAndAvoidsUpscalingOrZeroSizedEdges() {
        assertEquals(320 to 640, MobilePhoto.sample(1440, 2880, 640))
        assertEquals(512 to 1, MobilePhoto.sample(1920, 1, 512))
        assertEquals(1 to 512, MobilePhoto.sample(1, 1920, 512))
        assertEquals(84 to 172, MobilePhoto.sample(84, 172, 640))
        assertEquals(16f, MobilePhoto.radius(16, 400, 900), .001f)
        assertEquals(8f, MobilePhoto.radius(16, 450, 200), .001f)
    }

    @Test fun legacyBlurHasNoDarkBorderOrColourShiftEvenOnThinImages() {
        for ((w, h) in listOf(1 to 1, 3 to 17, 100 to 1, 1 to 64)) {
            val source = IntArray(w * h) { 0xff188fed.toInt() }
            val result = source.clone()
            MobilePhoto.soften(result, w, h, 32)
            assertArrayEquals(source, result)
        }
    }

    @Test fun legacyBlurIsSymmetricAndDiffusesEdgesInBothDirections() {
        val n = 17
        val image = IntArray(n * n) { i ->
            if (i % n in 6..10 && i / n in 6..10) 0xffff0000.toInt() else 0xff000000.toInt()
        }
        MobilePhoto.soften(image, n, n, 2)
        fun red(x: Int, y: Int) = image[y * n + x] ushr 16 and 255
        assertTrue(red(8, 8) in 1..254)
        assertTrue(red(5, 8) in 1 until red(8, 8))
        assertTrue(red(8, 5) in 1 until red(8, 8))
        for (y in 0 until n) for (x in 0 until n) {
            assertEquals(0xff000000.toInt(), image[y * n + x] and 0xff00ffff.toInt())
            assertEquals(red(x, y), red(n - 1 - x, y))
            assertEquals(red(x, y), red(x, n - 1 - y))
        }
    }
}
