// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class ElasticTest {
    private val clock = BroadcastFrameClock()
    private val scope = CoroutineScope(Dispatchers.Unconfined + clock)
    private var now = 0L
    private val focus = mutableFloatStateOf(0f)

    @After fun stop() = scope.cancel()

    private fun frames(count: Int, each: () -> Unit = {}) = repeat(count) {
        now += 8_333_333
        clock.sendFrame(now)
        each()
    }

    private fun sheet(dismiss: (() -> Unit)?) = SheetMotion(scope, 1f, focus).also {
        it.height = 500
        it.dismiss = dismiss
    }

    @Test fun aShortPullComesBackWithOneSoftRebound() {
        val sheet = sheet { fail("It closed") }
        sheet.drag(60f)
        assertEquals("It follows the finger", 60f, sheet.offset, .01f)
        assertTrue(focus.floatValue > .3f)
        sheet.letGo(0f)
        var lowest = 0f
        frames(180) { lowest = minOf(lowest, sheet.offset) }
        assertEquals(0f, sheet.offset, .001f)
        assertEquals(0f, focus.floatValue, .001f)
        assertTrue("One small rebound: $lowest", lowest < -1f && lowest > -12f)
    }

    @Test fun theSpeedOfTheFingerDecidesAndIsKept() {
        var closed = 0
        val sheet = sheet { closed++ }
        sheet.drag(40f)
        sheet.letGo(2400f)
        assertEquals(1, closed)
        frames(1)
        val first = sheet.offset
        frames(4)
        assertTrue("It keeps going at once", sheet.offset - first > 45f)
        // The same distance thrown upwards stays.
        val other = sheet { closed++ }
        other.drag(170f)
        other.letGo(-1500f)
        frames(200)
        assertEquals(1, closed)
        assertEquals(0f, other.offset, .001f)
    }

    @Test fun aSheetCanBeCaughtOnItsWayBack() {
        val sheet = sheet { }
        sheet.drag(90f)
        sheet.letGo(0f)
        frames(6)
        val at = sheet.offset
        assertTrue(at > 5f && at < 90f)
        sheet.drag(3f)
        frames(30)
        assertEquals("The finger owns it again", at + 3f, sheet.offset, .01f)
    }

    @Test fun aSheetThatMustStayAndTheUpperEndOnlyStretch() {
        val fixed = sheet(null)
        repeat(100) { fixed.drag(20f) }
        assertTrue(fixed.offset in 30f..74f)
        fixed.letGo(6000f)
        frames(200)
        assertEquals(0f, fixed.offset, .001f)
        val sheet = sheet { fail("It closed") }
        repeat(100) { sheet.drag(-20f) }
        assertTrue(sheet.offset in -74f..-30f)
    }

    @Test fun aHostThatKeepsTheSheetGetsItBackInPlace() {
        var asked = 0
        val sheet = sheet { asked++ }
        sheet.hostAnimates = false
        sheet.drag(200f)
        sheet.letGo(500f)
        assertEquals("It leaves the screen first", 0, asked)
        frames(260)
        assertEquals(1, asked)
        assertEquals(0f, sheet.offset, .001f)
    }

    @Test fun theListMovesBeforeTheSheetAndTheSheetReturnsBeforeTheList() {
        val sheet = sheet { }
        val link = sheet.connection
        assertEquals(Offset.Zero, link.onPreScroll(Offset(0f, 30f), NestedScrollSource.UserInput))
        assertEquals(Offset(0f, 30f), link.onPostScroll(Offset.Zero, Offset(0f, 30f), NestedScrollSource.UserInput))
        assertEquals(30f, sheet.offset, .01f)
        assertEquals(Offset(0f, -30f), link.onPreScroll(Offset(0f, -50f), NestedScrollSource.UserInput))
        assertEquals(0f, sheet.offset, .01f)
        assertEquals("A fling never drags the sheet", Offset.Zero,
            link.onPostScroll(Offset.Zero, Offset(0f, 30f), NestedScrollSource.SideEffect))
    }

    @Test fun aStrokeThatCameBackToTheTopDoesNotCarryTheSheet() {
        val sheet = sheet { fail("It closed") }
        val link = sheet.connection
        assertEquals(Offset.Zero, link.onPostScroll(Offset(0f, 90f), Offset(0f, 10f), NestedScrollSource.UserInput))
        assertEquals(Offset.Zero, link.onPostScroll(Offset.Zero, Offset(0f, 200f), NestedScrollSource.UserInput))
        assertEquals(0f, sheet.offset, 0f)
        // The next one starts at the top, so it does.
        scope.launch { link.onPreFling(Velocity(0f, 4000f)) }
        assertEquals(Offset(0f, 30f), link.onPostScroll(Offset.Zero, Offset(0f, 30f), NestedScrollSource.UserInput))
        assertEquals(30f, sheet.offset, .01f)
    }

    @Test fun theEndOfAListStretchesUndoesAndBounces() {
        val edge = ElasticEdge(92f)
        val atEnd: (Offset) -> Offset = { Offset.Zero }
        repeat(60) { edge.applyToScroll(Offset(0f, 20f), NestedScrollSource.UserInput, atEnd) }
        assertTrue(edge.isInProgress)
        var asked = Offset.Unspecified
        edge.applyToScroll(Offset(0f, -10f), NestedScrollSource.UserInput) { asked = it; it }
        assertEquals("The stretch goes first", Offset.Zero, asked)
        scope.launch { edge.applyToFling(Velocity(0f, -300f)) { Velocity.Zero } }
        frames(200)
        assertFalse(edge.isInProgress)
        // A fling that arrives with speed bounces, one that stops inside does not.
        scope.launch { edge.applyToFling(Velocity(0f, 4000f)) { Velocity(0f, 1000f) } }
        frames(3)
        assertTrue(edge.isInProgress)
        frames(200)
        assertFalse(edge.isInProgress)
        scope.launch { edge.applyToFling(Velocity(0f, 4000f)) { it } }
        assertFalse(edge.isInProgress)
        edge.applyToScroll(Offset(0f, 30f), NestedScrollSource.SideEffect, atEnd)
        assertFalse(edge.isInProgress)
    }
}
