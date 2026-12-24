// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** One controller, whatever its brand, seen as the Xbox 360 one that every PC game knows. */
internal class PadState {
    var buttons = 0
    /** X, Y, left trigger, right X, right Y, right trigger, hat X, hat Y. Same order as [AXES]. */
    val axes = IntArray(AXES.size)

    fun press(button: Int, down: Boolean) { buttons = if (down) buttons or (1 shl button) else buttons and (1 shl button).inv() }
    fun has(button: Int) = buttons ushr button and 1 != 0
    fun clear() { buttons = 0; axes.fill(0) }
    fun copyFrom(other: PadState) { buttons = other.buttons; other.axes.copyInto(axes) }
    fun same(other: PadState) = buttons == other.buttons && axes.contentEquals(other.axes)

    /** Sticks run from -1 to 1 and triggers from 0 to 1, as in Android. */
    fun stick(axis: Int, value: Float) { axes[axis] = (value.coerceIn(-1f, 1f) * if (value < 0) 32768 else 32767).toInt() }
    fun trigger(axis: Int, value: Float) { axes[axis] = (value.coerceIn(0f, 1f) * 255 + .5f).toInt() }
    fun hat(axis: Int, value: Int) { axes[axis] = value.coerceIn(-1, 1) }

    /** What the user is holding, in words. */
    fun describe(): List<String> = NAMES.filterIndexed { i, _ -> has(i) } +
        STICKS.filter { (_, x) -> maxOf(abs(axes[x]), abs(axes[x + 1])) > 8000 }.map { it.first } +
        listOfNotNull("L2".takeIf { axes[LT] > 40 }, "R2".takeIf { axes[RT] > 40 }, "Cruceta".takeIf { axes[HX] != 0 || axes[HY] != 0 })

    companion object {
        /** On an Xbox controller and on a PlayStation one, by number of button. */
        val NAMES = listOf("A o ✕", "B o ○", "X o □", "Y o △", "L1", "R1", "Select", "Start", "Logotipo", "L3", "R3")
        private val STICKS = listOf("Palanca izquierda" to 0, "Palanca derecha" to 3)
        const val A = 0; const val B = 1; const val X = 2; const val Y = 3; const val L1 = 4; const val R1 = 5
        const val SELECT = 6; const val START = 7; const val MODE = 8; const val L3 = 9; const val R3 = 10
        const val LX = 0; const val LY = 1; const val LT = 2; const val RX = 3; const val RY = 4; const val RT = 5
        const val HX = 6; const val HY = 7
        /** Numbers of linux/input-event-codes.h. Keep them as in packaging/pad.c. */
        private val KEYS = intArrayOf(0x130, 0x131, 0x133, 0x134, 0x136, 0x137, 0x13a, 0x13b, 0x13c, 0x13d, 0x13e)
        private val AXES = intArrayOf(0, 1, 2, 3, 4, 5, 0x10, 0x11)
        private const val EV_KEY = 1
        private const val EV_ABS = 3
        /** struct input_event on 64-bit Linux: seconds, microseconds, type, code, value. */
        const val EVENT_BYTES = 24
        val LONGEST = (KEYS.size + AXES.size + 1) * EVENT_BYTES

        fun buffer(): ByteBuffer = ByteBuffer.allocate(LONGEST).order(ByteOrder.LITTLE_ENDIAN)

        /** Writes what changed from [before], or everything when it is null. Leaves [out] empty if nothing did. */
        fun encode(before: PadState?, now: PadState, millis: Long, out: ByteBuffer) {
            out.clear()
            fun event(type: Int, code: Int, value: Int) {
                out.putLong(millis / 1000).putLong(millis % 1000 * 1000)
                out.putShort(type.toShort()).putShort(code.toShort()).putInt(value)
            }
            for (i in KEYS.indices) if (before == null || before.has(i) != now.has(i)) event(EV_KEY, KEYS[i], if (now.has(i)) 1 else 0)
            for (i in AXES.indices) if (before == null || before.axes[i] != now.axes[i]) event(EV_ABS, AXES[i], now.axes[i])
            if (out.position() > 0) event(0, 0, 0)
            out.flip()
        }
    }
}

/** What games ask a controller to do. Strong is the left motor and weak the right one. */
internal class Rumble {
    private val power = IntArray(EFFECTS)
    private val length = IntArray(EFFECTS)
    var strong = 0; private set
    var weak = 0; private set
    var millis = 0; private set

    /** Reads one message of packaging/pad.c. True when the motors must change. */
    fun accept(message: ByteBuffer): Boolean {
        val type = message.getShort(16).toInt() and 0xffff
        val code = message.getShort(18).toInt() and 0xffff
        val value = message.getInt(20)
        if (code >= EFFECTS) return false // Gain and autocentre.
        when (type) {
            EV_LENGTH -> length[code] = value and 0xffff
            EV_EFFECT -> power[code] = value
            EV_FF -> {
                strong = if (value > 0) power[code] ushr 16 else 0
                weak = if (value > 0) power[code] and 0xffff else 0
                // Zero means "until told otherwise". Never trust a game to say so.
                millis = if (length[code] in 1..LONGEST_MS) length[code] else LONGEST_MS
                return true
            }
        }
        return false
    }

    companion object {
        const val EFFECTS = 16
        const val LONGEST_MS = 5000
        const val EV_FF = 0x15
        const val EV_EFFECT = 0x7f01
        const val EV_LENGTH = 0x7f02
        /** The test of assets/desk/pad-test.py: 0 introduces it and 1 says that something arrived. */
        const val EV_TEST = 0x7f03
        /** Android counts the strength from 1 to 255. */
        fun amplitude(power: Int) = if (power <= 0) 0 else (power / 257).coerceIn(1, 255)
    }
}
