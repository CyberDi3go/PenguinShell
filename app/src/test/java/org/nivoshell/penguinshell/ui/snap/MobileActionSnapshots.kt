// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.OvalShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.ui.settings.*

class MobileActionSnapshots {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false, useDeviceResolution = false
    )

    private val mint = 0xff83efd3.toInt()

    @Test fun paddedPlatesReachTheRoundEdgeWithoutLosingTheirSymbol() {
        val green = 0xff21ca70.toInt()
        val navy = 0xff193041.toInt()
        fun tile(pad: Float): BitmapDrawable {
            val b = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val radius = 100f - pad
            with(Canvas(b)) {
                p.color = green
                drawRoundRect(pad, pad, 200f-pad, 200f-pad, radius*.55f, radius*.55f, p)
                p.color = -1
                drawCircle(100f, 100f, radius*.55f, p)
                p.color = navy
                drawCircle(100f, 100f, radius*.2f, p)
            }
            return BitmapDrawable(paparazzi.resources, b)
        }
        val mask = Class.forName("android.graphics.drawable.AdaptiveIconDrawable_Delegate").getField("sPath")
        val previous = mask.get(null)
        val images = try {
            // Deliberately inset the system mask. The launcher must apply its
            // own circular clip, irrespective of how Android clips other icons.
            mask.set(null, "M 6 6 H 94 V 94 H 6 Z")
            listOf(true, false).flatMap { mode ->
                val renderer = MobileIconRenderer(140, mode)
                listOf(renderer.render(tile(12f)),
                    renderer.render(AdaptiveIconDrawable(ColorDrawable(-1), tile(42f))),
                    renderer.render(AdaptiveIconDrawable(ColorDrawable(green), tile(16f))))
            }
        } finally {
            mask.set(null, previous)
        }
        for ((i, b) in images.withIndex()) {
            assertEquals(0, b.getPixel(0, 0) ushr 24)
            assertEquals(navy, b.getPixel(70, 70))
            assertEquals(-1, b.getPixel(95, 70))
            for (p in 0 until 360 step 5) {
                val angle = Math.toRadians(p.toDouble())
                val x = (70 + 65 * Math.cos(angle)).toInt()
                val y = (70 + 65 * Math.sin(angle)).toInt()
                // The new bevel changes brightness, never the underlying plate
                // or its coverage. A white margin or a dark fallback fails here.
                val pixel = b.getPixel(x, y)
                val g = pixel ushr 8 and 255
                assertTrue("Icon $i at $p degrees", pixel ushr 24 == 255 &&
                    g >= 112 && g > (pixel ushr 16 and 255) + 60 && g > (pixel and 255) + 38)
            }
        }
        paparazzi.snapshot {
            Column(Modifier.fillMaxSize().background(Color.Black),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                for (line in images.chunked(3)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (bmp in line) Image(bmp.asImageBitmap(), null, Modifier.size(80.dp))
                    }
                }
            }
        }
    }

    @Test fun directionalLightAndSingleRimAtEveryCatalogSize() {
        for (size in listOf(48, 96, 140, 216)) {
            // The original style has the same light, and its color stays as published in the middle.
            val white = MobileIconRenderer(size, false).render(ColorDrawable(-1))
            assertEquals(-1, white.getPixel(size / 2, size / 2))
            assertTrue(white.getPixel(size / 2, size - 3) ushr 8 and 255 < 240)
            val renderer = MobileIconRenderer(size, true)
            val neutral = 0xff808080.toInt()
            for (base in listOf(0xff000000.toInt(), neutral, -1)) {
                val image = renderer.render(ColorDrawable(base))
                fun green(x: Int, y: Int) =
                    image.getPixel(x * size / 96, y * size / 96) ushr 8 and 255
                assertEquals(base, image.getPixel(size / 2, size / 2))
                assertEquals(0, image.getPixel(0, 0) ushr 24)
                assertTrue(green(29, 14) > green(67, 82) + 12)
                if (base != -1) assertTrue(green(48, 1) > green(48, 5))
                if (base != 0xff000000.toInt()) assertTrue(green(48, 92) < green(48, 69))
            }
        }
    }

    @Test fun buttonAndAppArtHaveOpaqueDiscs() {
        val buttons = mobileMarks(paparazzi.resources, mint)
        assertEquals(setOf("terminal", "debian", "wrench", "drawer", "back", "find"), buttons.keys)
        val marks = buttons.values.map { (it as BitmapDrawable).bitmap }
        val colors = listOf(0xff2354fb.toInt(), 0xfffefefe.toInt(), 0xff20ca76.toInt())
        // Layoutlib leaves its public launcher mask unconfigured in a view-only preview.
        val mask = Class.forName("android.graphics.drawable.AdaptiveIconDrawable_Delegate").getField("sPath")
        val previous = mask.get(null)
        val icons = try {
            mask.set(null, "M 0 0 H 100 V 100 H 0 Z")
            listOf(true, false).flatMap { mode ->
                val renderer = MobileIconRenderer(140, mode)
                colors.flatMap { c ->
                    val glyph = InsetDrawable(ShapeDrawable(OvalShape()).apply { paint.color = c }, .30f)
                    listOf(renderer.render(glyph),
                        renderer.render(AdaptiveIconDrawable(ColorDrawable(0xff834643.toInt()), glyph)))
                }
            }
        } finally {
            mask.set(null, previous)
        }
        // Verify discs against actual software-rendered pixels, not XML declarations.
        for (bmp in marks + icons) {
            assertEquals(bmp.height, bmp.width)
            val last = bmp.width - 1
            for (p in listOf(0, last)) for (q in listOf(0, last)) {
                assertEquals(0, bmp.getPixel(p, q) ushr 24)
            }
            val radius = bmp.width / 2
            for (y in -radius..radius step 3) for (x in -radius..radius step 3) {
                if (x*x + y*y < (radius - 2) * (radius - 2)) {
                    assertEquals(255, bmp.getPixel(x + radius, y + radius) ushr 24)
                }
            }
        }
        paparazzi.snapshot {
            Column(Modifier.fillMaxSize().background(Color.Black),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                for (line in (marks + icons).chunked(3)) {
                    Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (bmp in line) Image(bmp.asImageBitmap(), null, Modifier.size(66.dp))
                    }
                }
            }
        }
    }

    private fun menu(narrow: Boolean, work: Boolean) {
        val icon = mobileMarks(paparazzi.resources, mint).getValue("terminal")
        paparazzi.snapshot {
            val density = LocalDensity.current
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalDensity provides Density(
                    density.density, if (narrow) 1.4f else 1f
                )) {
                    Box(Modifier.widthIn(max = if (narrow) 320.dp else 410.dp)) {
                        MobileActionCard(
                            label = if (work) "Correo profesional" else "Terminal",
                            packageName = "org.example.terminal",
                            profile = if (work) 10L else null,
                            icon = icon, favorite = work,
                            accent = Color(mint), removable = !work, enabled = true, message = null,
                            progress = { 1f }, onFavorite = {}, onHide = {}, onInfo = {},
                            onStore = {}, onUninstall = {}, onClose = {}
                        )
                    }
                }
            }
        }
    }

    @Test fun personalApp() = menu(narrow = false, work = false)
    @Test fun largeType() = menu(narrow = true, work = false)
    @Test fun workApp() = menu(narrow = false, work = true)
}
