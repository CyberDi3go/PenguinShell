// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.MotionEvent
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.ui.mobile.Flow
import org.nivoshell.penguinshell.ui.mobile.FloatingHome
import org.nivoshell.penguinshell.ui.mobile.Links
import org.nivoshell.penguinshell.ui.settings.mobileMarks
import java.io.File

/**
 * Drive the real view with touch events and draw it on a software canvas.
 * Set BALL_FRAMES to a folder to keep the pictures. Nothing is written otherwise.
 */
class MobileBallReplay {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar"
    )

    private val taps = mutableListOf<String>()

    private inner class Scene(count: Int = 11, layout: Int = Flow.FREE, links: Boolean = false) {
        val view = FloatingHome(paparazzi.context, object : FloatingHome.Listener {
            override fun onTap(id: String) { taps += id }
            override fun onHold(id: String, xPx: Float, yPx: Float) = Unit
        })
        val dp = view.resources.displayMetrics.density
        val bitmap: Bitmap = Bitmap.createBitmap((384 * dp).toInt(), (780 * dp).toInt(), Bitmap.Config.ARGB_8888)
        val flow: Flow
        private var clock = 1f

        init {
            val marks = mobileMarks(paparazzi.resources, 0xff83efd3.toInt()).values.toList()
            view.configure(80, false, true, false, 0xff83efd3.toInt(), 100)
            view.setInteraction(100, false)
            view.setElasticity(80)
            view.setTapWave(true)
            view.setMagnet(true)
            view.setLinks(links, 0)
            view.layout(0, 0, bitmap.width, bitmap.height)
            val icons = linkedMapOf<String, Drawable>()
            repeat(count) { icons["demo.app$it"] = marks[it % marks.size] }
            view.setApps(icons, false)
            view.setLabels(icons.keys.associateWith { "Aplicación " + it.removePrefix("demo.app") })
            view.setFormation(layout)
            // Layoutlib has no focused window. Simulate only the active lifecycle state.
            for (name in listOf("running", "subscribed")) set(name, true)
            flow = field("flow").get(view) as Flow
        }

        private fun field(name: String) =
            FloatingHome::class.java.getDeclaredField(name).apply { isAccessible = true }
        fun set(name: String, value: Any) = field(name).set(view, value)
        operator fun get(i: Int): Flow.Item = flow["demo.app$i"]

        fun step(frames: Int) = repeat(frames) {
            clock += 1 / 120f
            flow.step(1 / 120f, clock, 0f, 0f, false)
        }

        fun touch(action: Int, xDp: Float, yDp: Float, down: Long, at: Long) {
            val e = MotionEvent.obtain(down, at, action, xDp * dp, yDp * dp, 0)
            try { view.onTouchEvent(e) } finally { e.recycle() }
        }

        /** The clock of layoutlib stands still. Skip the fade of the name. */
        fun pause() = set("namedAt", SystemClock.uptimeMillis() - 1000)

        fun draw(name: String) {
            bitmap.eraseColor(Color.rgb(5, 9, 16))
            view.draw(Canvas(bitmap))
            val folder = System.getenv("BALL_FRAMES") ?: return
            File(folder).mkdirs()
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** Drag along a straight line, one touch sample and one physics step at a time. */
    private fun Scene.drag(from: Flow.Item, toX: Float, toY: Float, samples: Int = 60): Long {
        val x = from.x
        val y = from.y
        val start = SystemClock.uptimeMillis() - 1000
        touch(MotionEvent.ACTION_DOWN, x, y, start, start)
        for (i in 1..samples) {
            val t = i / samples.toFloat()
            touch(MotionEvent.ACTION_MOVE, x + (toX - x) * t, y + (toY - y) * t, start, start + i * 8L)
            step(1)
        }
        return start
    }

    @Test fun aTrappedIconFlattensAndRecovers() {
        val scene = Scene(5)
        val trapped = scene[0]
        trapped.x = 49f; trapped.y = 420f
        scene[1].x = 230f; scene[1].y = 422f
        scene[2].x = 200f; scene[2].y = 120f
        scene[3].x = 320f; scene[3].y = 250f
        scene[4].x = 300f; scene[4].y = 640f
        val start = scene.drag(scene[1], 107f, 421f)
        scene.step(60)
        scene.draw("pared")
        scene.pause()
        scene.draw("pared")
        assertTrue("Both icons share the space", scene[1].x - trapped.x < 62f)
        assertEquals("It stays under the finger", 421f, trapped.y, 14f)
        scene.touch(MotionEvent.ACTION_UP, 107f, 421f, start, start + 900)
        scene.step(90)
        assertTrue("The gap opens again", kotlin.math.hypot(scene[1].x - trapped.x, scene[1].y - trapped.y) > 78f)
    }

    @Test fun aCornerHoldsAWholeRowUnderTheFinger() {
        val scene = Scene(4)
        for ((i, at) in listOf(49f to 731f, 134f to 731f, 260f to 731f, 190f to 200f).withIndex()) {
            scene[i].x = at.first; scene[i].y = at.second
        }
        scene.drag(scene[2], 172f, 731f)
        scene.step(40)
        scene.draw("esquina")
        scene.pause()
        scene.draw("esquina")
        assertTrue(scene[2].x - scene[0].x < 150f)
        assertEquals("The middle icon stays in the row", 731f, scene[1].y, 12f)
    }

    @Test fun arrangementsAndEffectsDrawWithoutTouchingTheIcons() {
        for ((name, layout) in listOf("libre" to Flow.FREE, "orden" to Flow.ORDER, "orbita" to Flow.ORBIT)) {
            val scene = Scene(15, layout, links = true)
            scene.step(400)
            scene.draw(name)
        }
        for ((name, layout) in listOf("llena" to Flow.FREE, "llena-orden" to Flow.ORDER, "llena-orbita" to Flow.ORBIT)) {
            val scene = Scene(53, layout, links = true)
            scene.step(400)
            scene.draw(name)
        }
        val scene = Scene(13)
        scene.set("gathering", true)
        scene.set("holdX", 190 * scene.dp)
        scene.set("holdY", 400 * scene.dp)
        scene.set("gatherAt", SystemClock.uptimeMillis() - 700)
        scene.flow.attract(190f, 400f)
        scene.step(150)
        scene.draw("iman")
        scene.set("gathering", false)
        scene.flow.stopAttracting()
        scene.flow.wave(190f, 400f, 1500f)
        scene.step(14)
        scene.draw("onda")
        assertEquals(emptyList<String>(), taps)
    }

    @Test fun everyConnectionStyleDrawsDifferently() {
        val scene = Scene(9, links = true)
        scene.step(200)
        val pictures = (Links.LINE..Links.STARS).map { style ->
            scene.view.setLinks(true, style)
            scene.draw("conexion-$style")
            IntArray(scene.bitmap.width * scene.bitmap.height).also {
                scene.bitmap.getPixels(it, 0, scene.bitmap.width, 0, 0, scene.bitmap.width, scene.bitmap.height)
            }.contentHashCode()
        }
        assertEquals(5, pictures.distinct().size)
        assertEquals(Links.LINE, Links.of("unknown"))
    }

    @Test fun theRoofBringsEveryIconToTheThumbAndLetsThemGo() {
        for (layout in listOf(Flow.FREE, Flow.ORDER)) for (count in listOf(5, 14)) {
            val scene = Scene(count, layout)
            scene.step(300)
            val before = (0 until count).map { scene[it].x to scene[it].y }
            scene.view.setReach(true)
            scene.step(240)
            scene.draw("pulgar-$layout-$count")
            for (i in 0 until count) assertTrue("$layout $count: ${scene[i].y}", scene[i].y > 780 * .42f)
            for (i in 0 until count) for (j in 0 until i) assertTrue("They do not pile up",
                kotlin.math.hypot(scene[i].x - scene[j].x, scene[i].y - scene[j].y) > scene[i].size * .8f)
            val low = (0 until count).minOf { scene[it].y }
            scene.view.setReach(false)
            scene.step(270)
            val high = (0 until count).minOf { scene[it].y }
            assertTrue("They have the whole screen again: $low, $high", high < low - 40f)
            val away = (0 until count).map { kotlin.math.hypot(scene[it].x - before[it].first, scene[it].y - before[it].second) }.sorted()
            assertTrue("Back where they were: $away", away[count * 3 / 4] < 48f)
        }
        // A full Home has no room to spare.
        val full = Scene(53)
        full.view.setReach(true)
        full.step(200)
        assertTrue((0 until 53).minOf { full[it].y } < 200f)
    }

    @Test fun aStrokeOnTheBackgroundCarriesTheIconsAlong() {
        val scene = Scene(4)
        scene.step(60)
        val before = (0..3).map { scene[it].velocityX() }
        scene.flow.shove(900f, 0f)
        for (i in 0..3) assertTrue(scene[i].velocityX() - before[i] in 100f..421f)
        scene.step(1200)
        assertTrue("And they calm down", (0..3).all { kotlin.math.abs(scene[it].velocityX()) < 30f })
    }

    @Test fun aShortTapOnTheBackgroundPushesNeighboursAndOpensNothing() {
        val scene = Scene(2)
        scene[0].x = 120f; scene[0].y = 200f
        scene[1].x = 300f; scene[1].y = 700f
        val now = SystemClock.uptimeMillis()
        scene.touch(MotionEvent.ACTION_DOWN, 200f, 200f, now, now)
        scene.touch(MotionEvent.ACTION_UP, 200f, 200f, now, now + 60)
        scene.step(24)
        assertTrue(scene[0].velocityX() < -40f)
        assertTrue(taps.isEmpty())
    }

    @Test fun anIconKnowsItsBoundsForTheOpeningAnimation() {
        val scene = Scene(2)
        scene[0].x = 100f; scene[0].y = 200f
        val box = scene.view.iconBounds("demo.app0")
        assertEquals(100 * scene.dp, box.exactCenterX(), 1f)
        assertEquals(200 * scene.dp, box.exactCenterY(), 1f)
        assertEquals(scene[0].size * scene.dp, box.width().toFloat(), 1.5f)
        assertTrue(scene.view.iconBounds("missing").isEmpty)
    }
}
