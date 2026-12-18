// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.overlay

import kotlin.math.roundToInt

/** Coordinates use the safe viewport, excluding bars, cutout and the soft keyboard. */
internal data class MonitorDock(val right: Boolean, val heightFraction: Float) {
    fun x(travel: Int) = if (right) travel.coerceAtLeast(0) else 0
    fun y(travel: Int) = (travel.coerceAtLeast(0) * heightFraction.coerceIn(0f,1f)).roundToInt()

    fun drop(x: Float, y: Float, travelX: Int, travelY: Int) = MonitorDock(
        if (travelX > 0) x >= travelX * .5f else right,
        if (travelY > 0) (y / travelY).coerceIn(0f, 1f) else heightFraction
    )
}

internal fun meterNumber(value: Float?): String {
    if (value == null || !value.isFinite() || value < 0f) return "—"
    if (value < 10f) {
        val n = (value * 10).roundToInt()
        return if (n % 10 == 0) (n / 10).toString() else "${n/10},${n%10}"
    }
    return value.roundToInt().toString()
}

/** Reduce process sampling and UI wakeups when the panel is folded or saving power. */
internal fun monitorPeriod(expanded: Boolean, saving: Boolean): Long = when {
    !expanded && saving -> 6_000L
    saving -> 4_000L
    !expanded -> 3_000L
    else -> 1_500L
}
