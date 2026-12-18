/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.withTimeoutOrNull

/** veredicto puro de la pulsación larga con DOS dedos (paleta). */
object TwoFingerHold {
    enum class Verdict { WAIT, HOLDING, CANCEL }

 /** [travelPx] = lo que se ha movido el dedo que más se ha movido desde que había dos. */
    fun verdict(pressedCount: Int, travelPx: Float, slopPx: Float): Verdict = when {
        pressedCount < 2 -> Verdict.WAIT
        pressedCount > 2 -> Verdict.CANCEL // tres dedos = pánico
        travelPx > slopPx * 2f -> Verdict.CANCEL // se mueven: es un pellizco
        else -> Verdict.HOLDING
    }
}

/**
 * Pulsación larga con dos dedos quietos: [onHold] con el punto medio. Escucha en la pasada Main sin
 * consumir; un tercer dedo (pánico) o el movimiento (pellizco) la cancelan.
 */
fun Modifier.twoFingerHold(enabled: Boolean, onHold: (Offset) -> Unit): Modifier = composed {
    val hold by rememberUpdatedState(onHold)
    pointerInput(enabled) {
        if (!enabled) return@pointerInput
        val slop = viewConfiguration.touchSlop
        val holdMs = viewConfiguration.longPressTimeoutMillis
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
            val starts = HashMap<PointerId, Offset>()
 // Esperar a que haya exactamente dos dedos.
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Main)
                val pressed = ev.changes.filter { it.pressed }
                if (pressed.isEmpty() || pressed.size > 2) return@awaitEachGesture
                if (pressed.size == 2) { pressed.forEach { starts[it.id] = it.position }; break }
            }
            val fired = withTimeoutOrNull(holdMs) {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Main)
                    val pressed = ev.changes.filter { it.pressed }
                    val travel = pressed.maxOfOrNull { c -> starts[c.id]?.let { (c.position - it).getDistance() } ?: 0f } ?: 0f
                    if (TwoFingerHold.verdict(pressed.size, travel, slop) == TwoFingerHold.Verdict.CANCEL) return@withTimeoutOrNull false
                    if (pressed.size < 2) return@withTimeoutOrNull false
                }
                @Suppress("UNREACHABLE_CODE") false
            }
            if (fired == null) {
 // Pasó el tiempo con dos dedos quietos.
                val last = starts.values.toList()
                hold(Offset(last.map { it.x }.average().toFloat(), last.map { it.y }.average().toFloat()))
            }
 // Esperar a que se levanten todos los dedos.
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Main)
                if (ev.changes.none { it.pressed }) break
            }
        }
    }
}
