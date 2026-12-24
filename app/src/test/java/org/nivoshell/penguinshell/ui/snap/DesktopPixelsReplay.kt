// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import android.graphics.Bitmap
import android.graphics.Canvas
import app.cash.paparazzi.Paparazzi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.ui.desktop.DesktopSurface

/** Exercise real software bitmaps without starting a guest, socket or Android window. */
class DesktopPixelsReplay {
    @get:Rule val paparazzi = Paparazzi(theme = "android:Theme.Material.NoActionBar")

    @Test fun packedBlocksMatchTheOriginalBitmapPath() {
        val surface = DesktopSurface(paparazzi.context, {}, {})
        val wire = ByteBuffer.allocate(65536).order(ByteOrder.LITTLE_ENDIAN)
        val pixels = IntArray(32768)
        lateinit var reference: Bitmap

        fun resize(w: Int, h: Int) {
            surface.layout(0, 0, w, h)
            surface.start(w, h)
            reference = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        }

        fun block(x: Int, y: Int, w: Int, h: Int, first: Int, packed: Boolean = true) {
            wire.clear()
            for (i in 0 until w * h) {
                val value = (first + i) and 65535
                wire.putShort(value.toShort())
                // The baseline implementation expanded the channels before setPixels.
                val rgb = ((value and 0xf800) shl 8) or ((value and 0x07e0) shl 5) or
                    ((value and 31) shl 3)
                pixels[i] = 0xff000000.toInt() or rgb or ((rgb ushr 5) and 0x070007) or
                    ((rgb ushr 6) and 0x000300)
            }
            wire.flip()
            reference.setPixels(pixels, 0, w, x, y, w, h)
            val consumed = surface.pixels565(x, y, w, h, wire)
            assertEquals(packed, consumed)
            if (!consumed) surface.pixels(x, y, w, h, pixels)
        }

        fun compare() {
            surface.present()
            val w = reference.width
            val h = reference.height
            val actual = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            surface.draw(Canvas(actual))
            val expected = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(expected).drawBitmap(reference, 0f, 0f, null)
            fun Bitmap.read() = IntArray(w * h).also { getPixels(it, 0, w, 0, 0, w, h) }
            assertArrayEquals(expected.read(), actual.read())
        }

        try {
            resize(256, 256)
            block(0, 0, 256, 128, 0)
            block(0, 128, 256, 128, 32768)
            compare() // All 65,536 colours.
            block(17, 35, 182, 91, 64211)
            block(80, 67, 93, 90, 1500, packed = false)
            block(254, 253, 2, 3, 250, packed = false)
            compare() // Overlap, odd stride, tiny patch and untouched borders.
            resize(320, 88)
            block(0, 0, 320, 88, 125)
            compare() // The canvas must now write to the replacement bitmap.
            // Areas moved by the guest, overlapping in every direction and
            // taller than the staging strip.
            for ((to, from) in listOf((0 to 0) to (0 to 7), (0 to 9) to (0 to 0),
                (5 to 0) to (0 to 0), (0 to 3) to (6 to 0), (40 to 2) to (3 to 2))) {
                val w = 320 - maxOf(to.first, from.first)
                val h = 88 - maxOf(to.second, from.second)
                val moved = IntArray(w * h)
                reference.getPixels(moved, 0, w, from.first, from.second, w, h)
                reference.setPixels(moved, 0, w, to.first, to.second, w, h)
                surface.copy(to.first, to.second, w, h, from.first, from.second)
                compare()
            }
        } finally {
            surface.release()
        }
    }
}
