// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import kotlin.math.cos
import kotlin.math.sin

/**
 * The private language of both Steam Controllers. Without it they behave as a
 * mouse and a keyboard. Facts taken from the zlib-licensed drivers that Valve
 * publishes in SDL (SDL_hidapi_steam.c and SDL_hidapi_steam_triton.c).
 */
internal object SteamReport {
    const val VENDOR = 0x28de
    const val WIRED_2015 = 0x1102
    const val DONGLE_2015 = 0x1142
    const val WIRED_2026 = 0x1302
    val DONGLES_2026 = 0x1304..0x1305

    fun known(product: Int) = product == WIRED_2015 || product == DONGLE_2015 || product == WIRED_2026 || product in DONGLES_2026
    fun first(product: Int) = product == WIRED_2015 || product == DONGLE_2015
    /** Interfaces that carry controllers, one each. The others are the mouse and the keyboard. */
    fun speaks(product: Int, number: Int) = when (product) {
        WIRED_2015 -> number == 2
        DONGLE_2015 -> number in 1..4
        in DONGLES_2026 -> number in 2..5
        else -> true
    }

    enum class News { NONE, STATE, GONE, BACK }

    /** Feature reports, 64 bytes each, that leave the raw controller. */
    fun setup(product: Int): List<ByteArray> = if (first(product)) listOf(
        feature(0x81), feature(0x8e),
        // Settings: packets of version 2, both trackpads quiet, no smoothing.
        feature(0x87, 12, 49, 2, 0, 7, 7, 0, 8, 7, 0, 24, 0, 0))
        else listOf(feature(1, 0x87, 3, 9, 0, 0))
    /** Report number that goes with [setup]. */
    fun number(product: Int) = if (first(product)) 0 else 1
    /** The controller of 2026 returns to being a mouse if nobody insists. */
    fun insist(product: Int) = !first(product)
    fun restore(product: Int): List<ByteArray> = if (first(product)) listOf(feature(0x85), feature(0x8e)) else emptyList()

    private fun feature(vararg bytes: Int) = ByteArray(64).also { out -> bytes.forEachIndexed { i, b -> out[i] = b.toByte() } }
    private fun u8(d: ByteArray, at: Int) = d[at].toInt() and 0xff
    private fun s16(d: ByteArray, at: Int) = (u8(d, at) or (d[at + 1].toInt() shl 8))
    private fun i32(d: ByteArray, at: Int) = (s16(d, at) and 0xffff) or (s16(d, at + 2) shl 16)
    private fun flip(v: Int) = (-v).coerceAtMost(32767)

    fun read(product: Int, d: ByteArray, n: Int, out: PadState): News =
        if (first(product)) read2015(d, n, out) else read2026(d, n, out)

    private fun read2015(d: ByteArray, n: Int, out: PadState): News {
        if (n < 5 || u8(d, 0) != 1 || u8(d, 1) != 0) return News.NONE
        if (u8(d, 2) == 3) return when (u8(d, 4)) { 1 -> News.GONE; 2 -> News.BACK; else -> News.NONE }
        if (u8(d, 2) != 1 || n < 24) return News.NONE
        val b = i32(d, 8) and 0xffffff // The fourth byte is the left trigger.
        fun on(bit: Int) = b ushr bit and 1 != 0
        val onPad = on(19)
        val both = on(23)
        out.press(PadState.A, on(7)); out.press(PadState.B, on(5)); out.press(PadState.X, on(6)); out.press(PadState.Y, on(4))
        out.press(PadState.L1, on(3)); out.press(PadState.R1, on(2))
        out.press(PadState.SELECT, on(12)); out.press(PadState.MODE, on(13)); out.press(PadState.START, on(14))
        // Older firmware reports a click of the stick as one of the left pad.
        out.press(PadState.L3, on(22) || (on(17) && !onPad && !both)); out.press(PadState.R3, on(18))
        out.hat(PadState.HX, (if (on(9)) 1 else 0) - (if (on(10)) 1 else 0))
        out.hat(PadState.HY, (if (on(11)) 1 else 0) - (if (on(8)) 1 else 0))
        out.axes[PadState.LT] = u8(d, 11); out.axes[PadState.RT] = u8(d, 12)
        // The stick and the left pad share these fields. With both in use they take turns.
        if (!onPad) { out.axes[PadState.LX] = s16(d, 16); out.axes[PadState.LY] = flip(s16(d, 18)) }
        else if (!both) { out.axes[PadState.LX] = 0; out.axes[PadState.LY] = 0 }
        // The right pad is mounted at 15 degrees.
        val x = s16(d, 20); val y = s16(d, 22)
        out.axes[PadState.RX] = (COS * x - SIN * y).toInt().coerceIn(-32768, 32767)
        out.axes[PadState.RY] = flip((SIN * x + COS * y).toInt().coerceIn(-32768, 32767))
        return News.STATE
    }

    private fun read2026(d: ByteArray, n: Int, out: PadState): News {
        if (n < 2) return News.NONE
        when (u8(d, 0)) {
            0x46, 0x79 -> return when (u8(d, 1)) { 1 -> News.GONE; 2 -> News.BACK; else -> News.NONE }
            0x42, 0x45 -> if (n < 18) return News.NONE
            else -> return News.NONE
        }
        val b = i32(d, 2)
        fun on(bit: Int) = b ushr bit and 1 != 0
        out.press(PadState.A, on(0)); out.press(PadState.B, on(1)); out.press(PadState.X, on(2)); out.press(PadState.Y, on(3))
        out.press(PadState.L1, on(19)); out.press(PadState.R1, on(9))
        out.press(PadState.SELECT, on(14)); out.press(PadState.START, on(6)); out.press(PadState.MODE, on(16))
        out.press(PadState.L3, on(15)); out.press(PadState.R3, on(5))
        out.hat(PadState.HX, (if (on(11)) 1 else 0) - (if (on(12)) 1 else 0))
        out.hat(PadState.HY, (if (on(10)) 1 else 0) - (if (on(13)) 1 else 0))
        out.axes[PadState.LT] = s16(d, 6).coerceIn(0, 32767) shr 7; out.axes[PadState.RT] = s16(d, 8).coerceIn(0, 32767) shr 7
        out.axes[PadState.LX] = s16(d, 10); out.axes[PadState.LY] = flip(s16(d, 12))
        out.axes[PadState.RX] = s16(d, 14); out.axes[PadState.RY] = flip(s16(d, 16))
        return News.STATE
    }

    private val SIN = sin(.261799f)
    private val COS = cos(.261799f)
}
