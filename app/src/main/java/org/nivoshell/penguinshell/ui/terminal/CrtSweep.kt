// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.terminal

/** A slow sweep, independent of display refresh rate. Time is in milliseconds. */
internal class CrtSweep(strength: Int, speed: Int) {
    private val level = strength.coerceIn(1, 3)
    val lineAlpha = level * .036f
    val shadowAlpha = level * .043f
    val glowAlpha = level * .027f
    val period = when (speed.coerceIn(1, 3)) {
        1 -> 15_000L
        2 -> 9_000L
        else -> 6_000L
    }

    // An integral number of line pitches per sweep avoids a jump at the seam.
    fun phase(elapsed: Long): Float = (elapsed.coerceAtLeast(0L) % period) / period.toFloat()
    fun lineOffset(phase: Float, pitch: Float) = ((phase * 6f) % 1f - 1f) * pitch
    fun beamOffset(phase: Float, height: Float, beam: Float) = (height + beam) * phase - beam

    companion object {
        const val FRAME_MS = 67L
        fun canMove(animations: Boolean, resumed: Boolean, focused: Boolean, saving: Boolean) =
            animations && resumed && focused && !saving
    }
}
