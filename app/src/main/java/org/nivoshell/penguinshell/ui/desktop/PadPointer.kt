// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import kotlin.math.hypot
import kotlin.math.sign

/** Moves the desktop with a controller while no game has it open. Pure logic, without Android. */
internal class PadPointer(private val out: Output) {
    interface Output {
        fun move(dx: Float, dy: Float)
        fun button(mask: Int)
        /** Positive like a finger that drags the page down or to the right. */
        fun scroll(ticks: Int, horizontal: Boolean)
        fun key(sym: Int, down: Boolean)
        fun keyboard()
        fun menu()
    }

    private val before = PadState()
    private val now = PadState()
    private var mask = 0
    private var scrollX = 0f
    private var scrollY = 0f
    private var arrow = 0
    private var arrowAt = 0L

    /** True while something needs a new frame. */
    val moving get() = length(PadState.LX) > 0 || length(PadState.RX) > 0 || arrow != 0

    fun update(state: PadState, millis: Long) {
        before.copyFrom(now)
        now.copyFrom(state)
        fun pressed(b: Int) = now.has(b) && !before.has(b)
        val next = (if (now.has(PadState.A)) LEFT else 0) or (if (now.has(PadState.R3)) MIDDLE else 0) or (if (now.has(PadState.B)) RIGHT else 0)
        if (next != mask) { mask = next; out.button(next) }
        for ((button, sym) in KEYS) if (now.has(button) != before.has(button)) out.key(sym, now.has(button))
        if (pressed(PadState.X)) out.keyboard()
        if (pressed(PadState.Y) || pressed(PadState.MODE)) out.menu()
        val x = now.axes[PadState.HX]
        val y = now.axes[PadState.HY]
        val held = when { y < 0 -> UP; y > 0 -> DOWN; x < 0 -> LEFTWARD; x > 0 -> RIGHTWARD; else -> 0 }
        if (held != arrow) {
            if (arrow != 0) out.key(arrow, false)
            arrow = held
            if (held != 0) { out.key(held, true); arrowAt = millis + REPEAT_AFTER }
        }
    }

    /** [seconds] since the previous frame and [span] the longest side of the desktop, in its pixels. */
    fun frame(seconds: Float, span: Int, millis: Long) {
        val s = seconds.coerceIn(0f, .05f)
        val force = length(PadState.LX)
        if (force > 0) {
            // Slow near the centre to aim, and across the screen in about a second.
            val precise = if (now.axes[PadState.LT] > 100) .3f else 1f
            val step = span * (.05f + .95f * force * force) * precise * s
            val x = now.axes[PadState.LX].toFloat()
            val y = now.axes[PadState.LY].toFloat()
            val d = hypot(x, y)
            out.move(x / d * step, y / d * step)
        }
        if (length(PadState.RX) > 0) {
            scrollX += turn(PadState.RX) * SCROLL * s
            scrollY += turn(PadState.RY) * SCROLL * s
            val h = scrollX.toInt()
            val v = scrollY.toInt()
            scrollX -= h; scrollY -= v
            if (v != 0) out.scroll(-v, false)
            if (h != 0) out.scroll(-h, true)
        } else { scrollX = 0f; scrollY = 0f }
        if (arrow != 0 && millis >= arrowAt) { arrowAt = millis + REPEAT_EVERY; out.key(arrow, true) }
    }

    /** Nothing may stay pressed in Xfce when a game or a menu takes over. */
    fun release() {
        if (mask != 0) { mask = 0; out.button(0) }
        for ((button, sym) in KEYS) if (now.has(button)) out.key(sym, false)
        if (arrow != 0) { out.key(arrow, false); arrow = 0 }
        now.clear()
        scrollX = 0f; scrollY = 0f
    }

    private fun length(x: Int): Float {
        val d = hypot(now.axes[x].toFloat(), now.axes[x + 1].toFloat()) / 32767
        return ((d - DEAD) / (1 - DEAD)).coerceIn(0f, 1f)
    }
    private fun turn(axis: Int): Float {
        val v = now.axes[axis] / 32767f
        return sign(v) * ((kotlin.math.abs(v) - DEAD) / (1 - DEAD)).coerceAtLeast(0f)
    }

    companion object {
        const val DEAD = .16f
        private const val SCROLL = 14 // Notches per second.
        private const val REPEAT_AFTER = 420L
        private const val REPEAT_EVERY = 55L
        const val LEFT = 1; const val MIDDLE = 2; const val RIGHT = 4 // Buttons of X.
        private const val UP = 0xff52; private const val DOWN = 0xff54
        private const val LEFTWARD = 0xff51; private const val RIGHTWARD = 0xff53
        private val KEYS = listOf(PadState.START to 0xff0d, PadState.SELECT to 0xff1b,
            PadState.L1 to 0xff55, PadState.R1 to 0xff56)
    }
}
