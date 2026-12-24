// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PadTest {
    private fun events(before: PadState?, now: PadState): List<Triple<Int, Int, Int>> {
        val out = PadState.buffer()
        PadState.encode(before, now, 1_500, out)
        assertEquals(0, out.limit() % PadState.EVENT_BYTES)
        return List(out.limit() / PadState.EVENT_BYTES) { i ->
            val at = i * PadState.EVENT_BYTES
            assertEquals(1L, out.getLong(at)); assertEquals(500_000L, out.getLong(at + 8))
            Triple(out.getShort(at + 16).toInt(), out.getShort(at + 18).toInt(), out.getInt(at + 20))
        }
    }

    @Test fun onlyChangesTravelAndTheFirstStateIsWhole() {
        val before = PadState()
        val now = PadState().apply {
            press(PadState.A, true); press(PadState.R3, true); stick(PadState.LX, -1f); trigger(PadState.RT, 1f); hat(PadState.HY, 1)
        }
        assertEquals(listOf(Triple(1, 0x130, 1), Triple(1, 0x13e, 1), Triple(3, 0, -32768), Triple(3, 5, 255),
            Triple(3, 0x11, 1), Triple(0, 0, 0)), events(before, now))
        assertTrue(events(now, now).isEmpty())
        assertEquals(20, events(null, before).size)
        assertEquals(PadState.LONGEST, 20 * PadState.EVENT_BYTES)
        now.stick(PadState.LX, 3f); assertEquals(32767, now.axes[PadState.LX])
    }

    @Test fun theTestNamesWhatIsHeld() {
        val pad = PadState()
        assertTrue(pad.describe().isEmpty())
        pad.stick(PadState.LX, .1f) // Every stick rests a little off its centre.
        assertTrue(pad.describe().isEmpty())
        pad.press(PadState.X, true); pad.stick(PadState.RY, -1f); pad.trigger(PadState.RT, 1f); pad.hat(PadState.HX, 1)
        assertEquals(listOf("X o □", "Palanca derecha", "R2", "Cruceta"), pad.describe())
        assertFalse(Rumble().accept(ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).putShort(16, Rumble.EV_TEST.toShort()).putInt(20, 1)))
    }

    @Test fun vibrationIsBoundedAndIgnoresUnknownRequests() {
        val rumble = Rumble()
        fun tell(type: Int, code: Int, value: Int) = rumble.accept(ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(16, type.toShort()).putShort(18, code.toShort()).putInt(20, value))
        assertFalse(tell(Rumble.EV_LENGTH, 0, 300))
        assertFalse(tell(Rumble.EV_EFFECT, 0, 0xc0008000.toInt()))
        assertTrue(tell(Rumble.EV_FF, 0, 1))
        assertEquals(listOf(0xc000, 0x8000, 300), listOf(rumble.strong, rumble.weak, rumble.millis))
        tell(Rumble.EV_LENGTH, 0, 0)
        tell(Rumble.EV_FF, 0, 1)
        assertEquals(Rumble.LONGEST_MS, rumble.millis)
        tell(Rumble.EV_FF, 0, 0)
        assertEquals(0, rumble.strong + rumble.weak)
        assertFalse(tell(Rumble.EV_FF, 0x60, 0xffff))
        assertEquals(0, Rumble.amplitude(0)); assertEquals(1, Rumble.amplitude(1)); assertEquals(255, Rumble.amplitude(0xffff))
    }

    private class Desk : PadPointer.Output {
        val log = ArrayList<String>()
        var x = 0f; var y = 0f
        override fun move(dx: Float, dy: Float) { x += dx; y += dy }
        override fun button(mask: Int) { log += "button $mask" }
        override fun scroll(ticks: Int, horizontal: Boolean) { log += "scroll $ticks $horizontal" }
        override fun key(sym: Int, down: Boolean) { log += "key ${sym.toString(16)} $down" }
        override fun keyboard() { log += "keyboard" }
        override fun menu() { log += "menu" }
    }

    @Test fun pointerIgnoresTheRestingStickAndCrossesTheScreenInASecond() {
        val desk = Desk(); val pointer = PadPointer(desk); val pad = PadState()
        pad.stick(PadState.LX, .1f); pointer.update(pad, 0)
        assertFalse(pointer.moving)
        pad.stick(PadState.LX, 1f); pointer.update(pad, 0)
        assertTrue(pointer.moving)
        repeat(60) { pointer.frame(1 / 60f, 1600, 0) }
        assertEquals(1600f, desk.x, 5f); assertEquals(0f, desk.y, .01f)
        pad.trigger(PadState.LT, 1f); pointer.update(pad, 0); desk.x = 0f
        repeat(60) { pointer.frame(1 / 60f, 1600, 0) }
        assertEquals(480f, desk.x, 5f)
        // A stalled phone must not throw the pointer to the other side.
        desk.x = 0f; pointer.frame(3f, 1600, 0); assertTrue(desk.x < 30f)
        assertTrue(desk.log.isEmpty())
    }

    @Test fun buttonsClickTypeAndNeverStayPressed() {
        val desk = Desk(); val pointer = PadPointer(desk); val pad = PadState()
        pad.press(PadState.A, true); pointer.update(pad, 0); pointer.update(pad, 0)
        pad.press(PadState.B, true); pointer.update(pad, 0)
        pad.press(PadState.START, true); pad.press(PadState.X, true); pad.press(PadState.Y, true); pointer.update(pad, 0)
        assertEquals(listOf("button 1", "button 5", "key ff0d true", "keyboard", "menu"), desk.log)
        desk.log.clear()
        pointer.release(); pointer.release()
        assertEquals(listOf("button 0", "key ff0d false"), desk.log)
    }

    @Test fun theCrossRepeatsLikeAKeyAndTheRightStickScrolls() {
        val desk = Desk(); val pointer = PadPointer(desk); val pad = PadState()
        pad.hat(PadState.HY, -1); pointer.update(pad, 1000)
        pointer.frame(.016f, 1000, 1400)
        assertEquals(listOf("key ff52 true"), desk.log)
        pointer.frame(.016f, 1000, 1420); pointer.frame(.016f, 1000, 1430); pointer.frame(.016f, 1000, 1480)
        assertEquals(3, desk.log.size)
        pad.hat(PadState.HY, 0); pointer.update(pad, 1500)
        assertEquals("key ff52 false", desk.log.last()); assertFalse(pointer.moving)
        desk.log.clear()
        pad.stick(PadState.RY, 1f); pointer.update(pad, 0)
        repeat(8) { pointer.frame(.02f, 1000, 0) }
        assertEquals(listOf("scroll -1 false", "scroll -1 false"), desk.log)
    }

    @Test fun steamControllerOf2015() {
        val d = ByteArray(64); val pad = PadState(); val wired = SteamReport.WIRED_2015
        fun s16(at: Int, v: Int) { d[at] = v.toByte(); d[at + 1] = (v shr 8).toByte() }
        assertEquals(SteamReport.News.NONE, SteamReport.read(wired, d, 64, pad))
        d[0] = 1; d[2] = 1; d[3] = 60
        d[8] = 0x80.toByte(); d[9] = 0x01 // A and the upper part of the cross.
        d[11] = 200.toByte()
        s16(16, -32768); s16(18, -32768)
        assertEquals(SteamReport.News.STATE, SteamReport.read(wired, d, 64, pad))
        assertTrue(pad.has(PadState.A)); assertEquals(-1, pad.axes[PadState.HY])
        assertEquals(200, pad.axes[PadState.LT])
        assertEquals(-32768, pad.axes[PadState.LX]); assertEquals(32767, pad.axes[PadState.LY])
        d[2] = 3; d[4] = 1
        assertEquals(SteamReport.News.GONE, SteamReport.read(SteamReport.DONGLE_2015, d, 64, pad))
        for (n in 0..23) assertEquals(SteamReport.News.NONE, SteamReport.read(wired, byteArrayOf(1, 0, 1).copyOf(64), n, pad))
        assertTrue((SteamReport.setup(wired) + SteamReport.restore(wired)).all { it.size == 64 })
    }

    @Test fun steamControllerOf2026() {
        val d = ByteArray(64); val pad = PadState(); val wired = SteamReport.WIRED_2026
        d[0] = 0x42; d[2] = 1; d[3] = 2; d[6] = 0xff.toByte(); d[7] = 0x7f; d[12] = 0; d[13] = 0x80.toByte()
        assertEquals(SteamReport.News.STATE, SteamReport.read(wired, d, 54, pad))
        assertTrue(pad.has(PadState.A) && pad.has(PadState.R1) && !pad.has(PadState.B))
        assertEquals(255, pad.axes[PadState.LT]); assertEquals(32767, pad.axes[PadState.LY])
        for (n in 0..17) assertEquals(SteamReport.News.NONE, SteamReport.read(wired, d, n, pad))
        assertFalse(SteamReport.known(0x1303)); assertTrue(SteamReport.known(0x1304))
        assertTrue(SteamReport.speaks(0x1304, 2)); assertFalse(SteamReport.speaks(0x1304, 0))
    }
}
