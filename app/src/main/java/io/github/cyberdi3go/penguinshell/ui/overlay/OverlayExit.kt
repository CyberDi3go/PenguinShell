/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.overlay

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** Sale con cualquier toque o gesto (toque, arrastre o deslizamiento): basta con el primer dedo. */
internal fun Modifier.exitOnAnyPointer(onExit: () -> Unit): Modifier = pointerInput(onExit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        onExit()
    }
}

/** Cierra el overlay al pausar o salir de la app: ningún trabajo ni batería en segundo plano. */
@Composable
internal fun ExitOnPause(onExit: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val exit by rememberUpdatedState(onExit)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) exit()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}
