// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.view.MotionEvent
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.ui.mobile.BackgroundSwipe
import org.nivoshell.penguinshell.ui.mobile.FloatingHome

/** Replay actual View input. No device status bar, installed apps or sensors are required. */
class MobileTouchReplay {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar"
    )

    @Suppress("DEPRECATION")
    @Test fun onlyUninterruptedBackgroundSwipesNavigate() {
        val actions = mutableListOf<BackgroundSwipe>()
        val view = FloatingHome(paparazzi.context, object : FloatingHome.Listener {
            override fun onTap(id: String) = error("Unexpected tap on $id")
            override fun onHold(id: String, xPx: Float, yPx: Float) = error("Unexpected hold on $id")
            override fun onBackgroundSwipe(action: BackgroundSwipe) { actions += action }
        })
        val dp = view.resources.displayMetrics.density
        view.configure(48, false, false, false, 0xff83efd3.toInt(), 100)
        view.layout(0, 0, (360 * dp).toInt(), (640 * dp).toInt())

        fun page(drawer: Boolean): Rect {
            view.setApps(linkedMapOf("org.example.test" to ColorDrawable()), drawer)
            // Layoutlib has no focused Android window. Simulate only its active lifecycle state.
            FloatingHome::class.java.getDeclaredField("running").apply {
                isAccessible = true
                setBoolean(view, true)
            }
            return Rect().also {
                view.accessibilityNodeProvider!!.createAccessibilityNodeInfo(0)!!.getBoundsInParent(it)
            }
        }

        fun swipe(icon: Rect, dx: Int, dy: Int, drag: Boolean = false, interrupt: Int? = null) {
            val x = if (drag) icon.exactCenterX() else 180 * dp
            val y = if (drag) icon.exactCenterY() else (if (icon.centerY() > 320 * dp) 160 else 480) * dp
            fun send(action: Int, dt: Long, fraction: Float) {
                val e = MotionEvent.obtain(1000L, 1000L + dt, action,
                    x + fraction * dx * dp, y + fraction * dy * dp, 0)
                try { assertTrue(view.onTouchEvent(e)) } finally { e.recycle() }
            }
            send(MotionEvent.ACTION_DOWN, 0, 0f)
            send(MotionEvent.ACTION_MOVE, 70, .5f)
            if (interrupt != null) send(interrupt, 85, .6f)
            send(MotionEvent.ACTION_UP, 150, 1f)
        }

        val home = page(false)
        swipe(home, 0, 90)
        swipe(home, 100, 4)
        swipe(home, -100, 4)
        swipe(home, 0, -90)
        swipe(home, 80, 80)
        swipe(home, 0, 90, interrupt = MotionEvent.ACTION_CANCEL)
        swipe(home, 0, 90, interrupt = MotionEvent.ACTION_POINTER_DOWN)
        swipe(home, 0, 90, drag = true)
        val drawer = page(true)
        swipe(drawer, -100, 0)
        swipe(drawer, 100, 0)
        swipe(drawer, 0, 150)
        swipe(drawer, 0, -90)
        assertEquals(listOf(BackgroundSwipe.DOWN, BackgroundSwipe.RIGHT,
            BackgroundSwipe.LEFT, BackgroundSwipe.UP,
            // Up only moves the drawer. A short one has nothing to move.
            BackgroundSwipe.FILTER_DRAWER, BackgroundSwipe.FILTER_DRAWER, BackgroundSwipe.BACK), actions)

        actions.clear()
        val again = page(false)
        fun tap(at: Long, dx: Int = 0) {
            val y = (if (again.centerY() > 320 * dp) 160 else 480) * dp
            for ((action, dt) in listOf(MotionEvent.ACTION_DOWN to 0L, MotionEvent.ACTION_UP to 60L)) {
                val e = MotionEvent.obtain(at, at + dt, action, (180 + dx) * dp, y, 0)
                try { assertTrue(view.onTouchEvent(e)) } finally { e.recycle() }
            }
        }
        tap(5000)
        assertTrue(actions.isEmpty())
        tap(5200)
        // A third tap starts over instead of repeating the action.
        tap(5400)
        assertEquals(listOf(BackgroundSwipe.DOUBLE_TAP), actions)
        tap(7000)
        tap(7200, dx = 90)
        tap(8000)
        assertEquals(1, actions.size)
    }

    /** Home and the drawer switched by the same listener that the app uses, without its frame clock. */
    private inner class Pages {
        val actions = mutableListOf<BackgroundSwipe>()
        var drawer = false
        val view: FloatingHome = FloatingHome(paparazzi.context, object : FloatingHome.Listener {
            override fun onTap(id: String) = error("Unexpected tap on $id")
            override fun onHold(id: String, xPx: Float, yPx: Float) = error("Unexpected hold on $id")
            override fun onBackgroundSwipe(action: BackgroundSwipe) {
                actions += action
                if (action == BackgroundSwipe.UP) drawer = true
                if (action == BackgroundSwipe.BACK) drawer = false
                if (action == BackgroundSwipe.RETURN) drawer = !drawer
            }
        })
        val dp = view.resources.displayMetrics.density
        private var down = 0L
        private var now = 1000L
        val progress get() = get("reveal").let { r -> r.javaClass.getDeclaredField("progress").apply { isAccessible = true }.getFloat(r) }
        val moving get() = FloatingHome::class.java.getDeclaredField("previous").apply { isAccessible = true }.get(view) != null

        init {
            FloatingHome::class.java.getDeclaredField("assumeShown").apply { isAccessible = true }.setBoolean(view, true)
            view.setCalm(true)
            view.configure(60, false, true, false, 0xff83efd3.toInt(), 0)
            view.setPageDrag(true, true)
            view.layout(0, 0, (384 * dp).toInt(), (780 * dp).toInt())
            show()
        }

        private fun get(name: String): Any = FloatingHome::class.java.getDeclaredField(name).apply { isAccessible = true }.get(view)!!

        fun show() {
            view.setApps((0 until if (drawer) 80 else 2).associateTo(linkedMapOf()) { "org.example.a$it" to ColorDrawable() }, drawer)
            // The search bar of the drawer takes its place below, also in the middle of a stroke.
            view.layout(0, 0, (384 * dp).toInt(), ((if (drawer) 660 else 780) * dp).toInt())
        }

        fun touch(action: Int, y: Float) {
            now += 16
            if (action == MotionEvent.ACTION_DOWN) down = now
            // A gap between the columns of the drawer, and far from both favourites.
            val e = MotionEvent.obtain(down, now, action, 6 * dp, y * dp, 0)
            try { view.onTouchEvent(e) } finally { e.recycle() }
        }

        /** Let the spring run. The clock of layoutlib stands still, so it gets one of its own. */
        fun settle() {
            val reveal = get("reveal")
            val update = reveal.javaClass.getDeclaredMethod("update", Long::class.java).apply { isAccessible = true }
            val start = android.os.SystemClock.uptimeMillis()
            for (t in 1..160) update.invoke(reveal, start + t * 8L)
        }
        fun returned() = get("reveal").let { r -> r.javaClass.getDeclaredMethod("hasReturned").apply { isAccessible = true }.invoke(r) as Boolean }
    }

    @Test fun theDrawerFollowsTheFingerInBothDirections() {
        val pages = Pages()
        pages.touch(MotionEvent.ACTION_DOWN, 700f)
        pages.touch(MotionEvent.ACTION_MOVE, 660f)
        assertEquals("The page starts with the stroke, not at its end", listOf(BackgroundSwipe.UP), pages.actions)
        pages.show()
        pages.touch(MotionEvent.ACTION_MOVE, 560f)
        assertEquals(.4f, pages.progress, .02f)
        pages.touch(MotionEvent.ACTION_MOVE, 610f)
        assertEquals("And back with it", .2f, pages.progress, .02f)
        pages.touch(MotionEvent.ACTION_MOVE, 440f)
        pages.touch(MotionEvent.ACTION_UP, 430f)
        pages.settle()
        assertEquals(1f, pages.progress, .001f)
        assertTrue(pages.drawer)

        // Letting go of a page near its start leaves everything as it was.
        val other = Pages()
        other.touch(MotionEvent.ACTION_DOWN, 700f)
        other.touch(MotionEvent.ACTION_MOVE, 660f)
        other.show()
        repeat(12) { other.touch(MotionEvent.ACTION_MOVE, 600f) }
        other.touch(MotionEvent.ACTION_UP, 600f)
        other.settle()
        assertTrue(other.returned())
        assertTrue("The old page is still the one on screen", other.moving)
    }

    @Test fun aFlickCanEndBeforeTheNextPageIsReady() {
        val pages = Pages()
        pages.touch(MotionEvent.ACTION_DOWN, 700f)
        pages.touch(MotionEvent.ACTION_MOVE, 650f)
        pages.touch(MotionEvent.ACTION_MOVE, 600f)
        pages.touch(MotionEvent.ACTION_UP, 560f)
        assertEquals(listOf(BackgroundSwipe.UP), pages.actions)
        pages.show()
        pages.settle()
        assertEquals(1f, pages.progress, .001f)
        assertTrue(pages.drawer)
    }

    @Test fun aPageInFlightCanBeCaught() {
        val pages = Pages()
        pages.touch(MotionEvent.ACTION_DOWN, 700f)
        pages.touch(MotionEvent.ACTION_MOVE, 660f)
        pages.show()
        repeat(12) { pages.touch(MotionEvent.ACTION_MOVE, 500f) }
        pages.touch(MotionEvent.ACTION_UP, 500f)
        val at = pages.progress
        pages.touch(MotionEvent.ACTION_DOWN, 300f)
        pages.settle()
        assertEquals("It stops under the finger", at, pages.progress, .001f)
        repeat(12) { pages.touch(MotionEvent.ACTION_MOVE, 440f) }
        assertTrue(pages.progress < at - .4f)
        pages.touch(MotionEvent.ACTION_UP, 440f)
        pages.settle()
        assertTrue(pages.returned())
    }

    @Test fun aStrokeOnAnIconMovesTheDrawerAndASidewaysOneGrabsIt() {
        for (physics in listOf(false, true)) {
            val taps = mutableListOf<String>()
            val actions = mutableListOf<BackgroundSwipe>()
            val view = FloatingHome(paparazzi.context, object : FloatingHome.Listener {
                override fun onTap(id: String) { taps += id }
                override fun onHold(id: String, xPx: Float, yPx: Float) = error("Unexpected hold on $id")
                override fun onBackgroundSwipe(action: BackgroundSwipe) { actions += action }
            })
            val dp = view.resources.displayMetrics.density
            view.setCalm(true)
            view.configure(80, false, true, false, 0xff83efd3.toInt(), 0)
            view.layout(0, 0, (384 * dp).toInt(), (780 * dp).toInt())
            view.setApps((0 until 90).associateTo(linkedMapOf()) { "org.example.a$it" to ColorDrawable() }, true)
            fun set(name: String, value: Boolean) = FloatingHome::class.java.getDeclaredField(name).run { isAccessible = true; setBoolean(view, value) }
            set("running", true)
            set("subscribed", physics)
            var now = 1000L
            fun touch(action: Int, x: Float, y: Float, wait: Long = 16) {
                now += wait
                val e = MotionEvent.obtain(1000L, now, action, x, y, 0)
                try { assertTrue(view.onTouchEvent(e)) } finally { e.recycle() }
            }
            fun swipe(from: Rect, dx: Float, dy: Float) {
                val x = from.exactCenterX(); val y = from.exactCenterY()
                touch(MotionEvent.ACTION_DOWN, x, y)
                for (i in 1..10) touch(MotionEvent.ACTION_MOVE, x + dx * dp * i / 10, y + dy * dp * i / 10)
                touch(MotionEvent.ACTION_UP, x + dx * dp, y + dy * dp)
            }
            fun at(i: Int) = view.iconBounds("org.example.a$i")

            val start = at(40).top
            swipe(at(20), 6f, -200f)
            assertTrue(at(40).top < start - 140 * dp)
            assertTrue(taps.isEmpty() && actions.isEmpty())
            // The touch that stops a running drawer only stops it.
            var spot = at(24)
            touch(MotionEvent.ACTION_DOWN, spot.exactCenterX(), spot.exactCenterY())
            touch(MotionEvent.ACTION_UP, spot.exactCenterX(), spot.exactCenterY())
            assertTrue(taps.isEmpty())
            spot = at(24)
            touch(MotionEvent.ACTION_DOWN, spot.exactCenterX(), spot.exactCenterY())
            touch(MotionEvent.ACTION_UP, spot.exactCenterX(), spot.exactCenterY())
            assertEquals(listOf("org.example.a24"), taps)

            if (physics) {
                val below = at(60).top
                val x = at(24).left
                swipe(at(24), -70f, 10f)
                assertEquals(below, at(60).top)
                assertTrue(at(24).left < x - 40 * dp)
            }
            // From the middle of the list, down only moves it.
            swipe(at(24), 0f, 100f)
            assertTrue(actions.isEmpty())
            view.seekDrawer(1, "org.example.a0")
            view.setDrawerQuery("a")
            swipe(at(8), 0f, 220f)
            assertEquals(listOf(BackgroundSwipe.BACK), actions)
        }
    }

    /** The bar and the keyboard of the drawer once squeezed Home behind it, which came back in another order. */
    @Test fun nothingThatHappensInTheDrawerMovesHome() {
        val view = FloatingHome(paparazzi.context, object : FloatingHome.Listener {
            override fun onTap(id: String) = Unit
            override fun onHold(id: String, xPx: Float, yPx: Float) = Unit
        })
        val dp = view.resources.displayMetrics.density
        FloatingHome::class.java.getDeclaredField("assumeShown").apply { isAccessible = true }.setBoolean(view, true)
        view.setCalm(true)
        view.configure(72, false, true, false, 0xff83efd3.toInt(), 0)
        fun size(height: Int) = view.layout(0, 0, (384 * dp).toInt(), (height * dp).toInt())
        fun show(drawer: Boolean) = view.setApps((0 until if (drawer) 80 else 14).associateTo(linkedMapOf()) { "org.example.a$it" to ColorDrawable() }, drawer)
        size(800)
        show(false)
        fun home() = (0 until 14).map { view.iconBounds("org.example.a$it") }
        val before = home()
        show(true)
        size(660)
        view.setDrawerDense(true)
        for (height in listOf(600, 480, 360, 300)) size(height)
        view.setDrawerDense(false)
        size(660)
        show(false)
        size(800)
        assertEquals(before, home())
    }

    @Test fun withoutPhysicsAnIconIsPlacedByHandAndItsOrderIsKept() {
        for (animated in listOf(true, false)) {
            var order: List<String>? = null
            val view = FloatingHome(paparazzi.context, object : FloatingHome.Listener {
                override fun onTap(id: String) = error("Unexpected tap on $id")
                override fun onHold(id: String, xPx: Float, yPx: Float) = error("Unexpected hold on $id")
                override fun onOrder(ids: List<String>) { order = ids }
            })
            val dp = view.resources.displayMetrics.density
            FloatingHome::class.java.getDeclaredField("assumeShown").apply { isAccessible = true }.setBoolean(view, true)
            view.setPhysics(false)
            view.configure(72, false, animated, false, 0xff83efd3.toInt(), 100)
            view.layout(0, 0, (384 * dp).toInt(), (800 * dp).toInt())
            view.setApps((0 until 12).associateTo(linkedMapOf()) { "org.example.a$it" to ColorDrawable() }, false)
            fun at(i: Int) = view.iconBounds("org.example.a$i")
            val from = at(2)
            val to = at(9)
            var now = 1000L
            fun touch(action: Int, t: Float) {
                now += 16
                val e = MotionEvent.obtain(1000L, now, action, from.exactCenterX() + (to.exactCenterX() - from.exactCenterX()) * t,
                    from.exactCenterY() + (to.exactCenterY() - from.exactCenterY()) * t, 0)
                try { assertTrue(view.onTouchEvent(e)) } finally { e.recycle() }
            }
            touch(MotionEvent.ACTION_DOWN, 0f)
            for (i in 1..12) touch(MotionEvent.ACTION_MOVE, i / 12f)
            touch(MotionEvent.ACTION_UP, 1f)
            assertEquals("It waits for the hand to finish", null, order)
            view.setPaused(true)
            assertEquals("org.example.a2", order!![9])
            assertEquals(12, order!!.distinct().size)
        }
    }
}
