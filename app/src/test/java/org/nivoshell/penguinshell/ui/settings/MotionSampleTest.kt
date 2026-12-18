// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test

class MotionSampleTest {
    @Test fun changingDiameterNeverLeavesGravityPreviewDiscsInTheAir() {
        val sample = MotionSample(true)
        for (width in listOf(128f, 246f, 285f, 322f, 460f)) {
            for (d in 28..80) {
                sample.layout(width, 248f, d.toFloat(), 100)
                val size = sample.items[0].size
                val floor = 248f - minOf(9f, minOf(width, 248f) * .04f) - size / 2
                val pitch = org.nivoshell.penguinshell.ui.mobile.Flow.pitch(size)
                for (p in sample.items) {
                    assertTrue(p.y <= floor + .01f)
                    if (p.y < floor - .01f) assertTrue(sample.items.any { other ->
                        other.y > p.y && kotlin.math.abs(kotlin.math.hypot(p.x - other.x, p.y - other.y) - pitch) < .02f
                    })
                }
            }
        }
    }

    @Test fun keepsDragAcrossResizeAndClearsHiddenVelocityOnStop() {
        val sample = MotionSample(false)
        sample.layout(360f, 248f, 80f, 100)
        sample.grab(1)
        sample.layout(320f, 248f, 72f, 100)
        sample.move(130f, 100f, .04f)
        assertEquals(130f, sample.items[1].x, .1f)
        sample.release(1900f, -250f)
        sample.advance(.02f)
        sample.stop()
        sample.items.forEach {
            assertEquals(0f, it.velocityX(), 0f)
            assertEquals(0f, it.velocityY(), 0f)
        }
    }

    @Test fun staysStillUntilInteractionAndAfterFourSeconds() {
        for (gravity in listOf(false, true)) {
            val sample = MotionSample(gravity)
            sample.layout(280f, 230f, 44f, 100)
            val item = sample.items.first()
            val x = item.x
            val y = item.y
            sample.advance(.05f)
            assertFalse(sample.playing)
            assertEquals(x, item.x, 0f)
            assertEquals(y, item.y, 0f)
            sample.launch()
            sample.advance(.033f)
            assertTrue(sample.playing)
            assertTrue(item.x != x || item.y != y)
            repeat(246) { sample.advance(1f / 60) }
            assertFalse(sample.playing)
            val frozenX = item.x
            val frozenY = item.y
            sample.advance(.05f)
            assertEquals(frozenX, item.x, 0f)
            assertEquals(frozenY, item.y, 0f)
        }
    }

    @Test fun anEmptySwipeCanScrollAndCancellationReleasesTheDisc() {
        val sample = MotionSample(false)
        sample.layout(320f, 230f, 44f, 60)
        assertEquals(-1, sample.hit(1f, 1f))
        val icon = sample.items[1]
        assertEquals(1, sample.hit(icon.x, icon.y))
        sample.grab(1)
        sample.move(130f, 125f, .04f)
        assertEquals(130f, icon.x, .1f)
        assertEquals(125f, icon.y, .1f)
        sample.stop()
        sample.release(3000f, 0f)
        assertEquals(-1, sample.held)
        assertFalse(sample.playing)
        sample.grab(1)
        sample.tap()
        sample.advance(.016f)
        assertTrue(sample.playing)
        assertTrue(icon.x > 130f)
    }

    @Test fun sizeAndSpeedFollowTheSameControlsAsTheMobileScreen() {
        fun distance(intensity: Int): Float {
            val sample = MotionSample(false)
            sample.layout(360f, 230f, 28f, intensity)
            sample.grab(2)
            sample.move(110f, 110f, .04f)
            sample.release(400f, 0f)
            sample.advance(.02f)
            return sample.items[2].x - 110f
        }
        assertTrue(distance(140) > distance(60))
        for (gravity in listOf(false, true)) {
            val sample = MotionSample(gravity)
            for (width in listOf(108f, 170f, 240f, 265f, 320f, 640f, 1000f)) {
                for (d in 28..80) {
                    sample.layout(width, 230f, d.toFloat(), 100)
                    for (item in sample.items) {
                        if (width >= 240f) assertEquals(d.toFloat(), item.size, .01f)
                        assertTrue(item.x in item.size * .5f..width - item.size * .5f)
                        assertTrue(item.y in item.size * .5f..230f - item.size * .5f)
                    }
                }
            }
        }
    }
}
