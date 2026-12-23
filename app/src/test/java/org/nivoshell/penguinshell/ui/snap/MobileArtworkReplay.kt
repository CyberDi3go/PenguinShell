// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import app.cash.paparazzi.Paparazzi
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.core.AppMatcher.App
import org.nivoshell.penguinshell.ui.mobile.FloatingHome
import org.nivoshell.penguinshell.ui.settings.MobileArtwork
import org.nivoshell.penguinshell.ui.settings.MobileCatalog
import org.nivoshell.penguinshell.ui.settings.MobileContent
import org.nivoshell.penguinshell.ui.settings.VisibleAppIndex

/** Check what the view actually paints as two profiles finish loading out of order. */
class MobileArtworkReplay {
    @get:Rule val paparazzi = Paparazzi(theme = "android:Theme.Material.NoActionBar")

    @Suppress("DEPRECATION")
    @Test fun delayedImagesFollowTheirKeysAcrossFiltersWithoutMovingTheBodies() {
        val view = FloatingHome(paparazzi.context, object : FloatingHome.Listener {
            override fun onTap(id: String) = error(id)
            override fun onHold(id: String, xPx: Float, yPx: Float) = error(id)
        })
        view.configure(48, false, false, false, Color.WHITE, 0)
        view.layout(0, 0, 960, 1600)
        fun icon(color: Int): Drawable {
            val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(color)
            return BitmapDrawable(view.resources, bitmap)
        }
        val display = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(display)
        val first = App("Mail", "org.mail")
        val second = App("Mail (work)", "org.mail@7")
        val index = VisibleAppIndex(listOf(first, second))
        val sizes = index.apps.associate { it.packageName to 64 }
        val catalog = MobileCatalog<Drawable>().apply { prepare(sizes.keys, 1, sizes) }
        val art = MobileArtwork(catalog, 1, sizes) { icon(Color.GRAY) }
        fun page(shown: List<App>) = MobileContent(shown, art, mapOf("back" to icon(Color.WHITE)),
            index, drawer = true, searching = false, showSearch = false, showDrawer = false, widgets = emptyList())
        fun center(slot: Int): Rect {
            FloatingHome::class.java.getDeclaredField("running").apply {
                isAccessible = true
                setBoolean(view, true)
            }
            return Rect().also {
                view.accessibilityNodeProvider!!.createAccessibilityNodeInfo(slot)!!.getBoundsInParent(it)
            }
        }
        fun pixel(slot: Int): Int {
            display.eraseColor(Color.TRANSPARENT)
            view.draw(canvas)
            val bounds = center(slot)
            return display.getPixel(bounds.centerX(), bounds.centerY())
        }
        val all = page(index.apps)
        all.bind(view)
        val original = center(2)
        assertEquals(Color.GRAY, pixel(2))
        art.publish(catalog.revision, mapOf(second.packageName to icon(Color.BLUE)))
        all.bind(view)
        assertEquals(original, center(2))
        assertEquals(Color.GRAY, pixel(1))
        assertEquals(Color.BLUE, pixel(2))
        val filtered = page(listOf(second))
        filtered.bind(view)
        art.publish(catalog.revision, mapOf(first.packageName to icon(Color.RED)))
        filtered.bind(view)
        view.updateImage(1, first.packageName, icon(Color.RED))
        assertEquals(Color.BLUE, pixel(1))
        all.bind(view)
        assertEquals(Color.RED, pixel(1))
        assertEquals(Color.BLUE, pixel(2))
    }
}
