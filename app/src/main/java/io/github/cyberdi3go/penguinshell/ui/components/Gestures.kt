/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.components

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Gesto de pánico: tres dedos quietos durante [holdMillis] en cualquier parte.
 * Escucha en la pasada Initial SIN consumir nada hasta que se dispara, así el scroll,
 * el pellizco y los toques normales siguen igual. Si los dedos se mueven más de
 * 2× touchSlop o se levanta alguno antes de tiempo, se cancela.
 */
fun Modifier.threeFingerLongPress(holdMillis: Long = 800, onTrigger: () -> Unit): Modifier = composed {
    val trigger by rememberUpdatedState(onTrigger)
    pointerInput(holdMillis) {
        val slop = viewConfiguration.touchSlop * 2
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var deadline = -1L
            var start: Map<PointerId, Offset> = emptyMap()
            var cancelled = false
            var fired = false
            while (true) {
                val ev: PointerEvent? = if (deadline > 0 && !cancelled && !fired) {
                    val remaining = deadline - SystemClock.uptimeMillis()
                    if (remaining <= 0) null
                    else withTimeoutOrNull(remaining) { awaitPointerEvent(PointerEventPass.Initial) }
                } else {
                    awaitPointerEvent(PointerEventPass.Initial)
                }
                if (ev == null) {
                    fired = true
                    trigger()
                    continue
                }
                val pressed = ev.changes.filter { it.pressed }
                if (pressed.isEmpty()) break
                if (fired) {
                    ev.changes.forEach { it.consume() } // el resto del gesto ya no hace nada más
                    continue
                }
                if (cancelled) continue
                if (pressed.size >= 3) {
                    if (deadline < 0) {
                        deadline = SystemClock.uptimeMillis() + holdMillis
                        start = pressed.associate { it.id to it.position }
                    } else if (pressed.any { p ->
                            val s = start[p.id]
                            s == null || (p.position - s).getDistance() > slop
                        }
                    ) {
                        cancelled = true
                    }
                } else if (deadline > 0) {
                    cancelled = true
                }
            }
        }
    }
}
