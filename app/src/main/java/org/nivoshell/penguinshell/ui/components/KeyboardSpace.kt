/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.components

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.collectLatest
import org.nivoshell.penguinshell.core.BottomInsetPolicy

/**
 * Deja el contenido en la parte de la pantalla que queda libre: sin teclado, barras ni cámara.
 * Lo que ya haya descontado un contenedor no se descuenta otra vez.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Modifier.clearOfKeyboard(): Modifier {
    val safe = WindowInsets.displayCutout.union(WindowInsets.systemBars)
    return windowInsetsPadding(if (BottomInsetPolicy.reserveIme(WindowInsets.isImeVisible)) safe.union(WindowInsets.ime) else safe)
}

/**
 * Mantiene a la vista el campo donde se escribe. Se repite cuando el teclado cambia de altura,
 * porque Android enfoca el campo antes de que el teclado termine de salir.
 */
@Composable
fun Modifier.staysInView(): Modifier {
    val place = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(focused, density) {
        if (focused) snapshotFlow { ime.getBottom(density) }.collectLatest {
            kotlinx.coroutines.delay(SETTLE_MS)
            place.bringIntoView()
        }
    }
    return bringIntoViewRequester(place).onFocusChanged { focused = it.hasFocus }
}

/** El teclado cambia de altura en cada fotograma mientras sale: se espera a que se pare. */
private const val SETTLE_MS = 60L
