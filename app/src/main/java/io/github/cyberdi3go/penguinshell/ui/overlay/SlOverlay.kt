/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import io.github.cyberdi3go.penguinshell.R
import io.github.cyberdi3go.penguinshell.core.SlFrames
import io.github.cyberdi3go.penguinshell.ui.LocalAnimationsEnabled
import kotlinx.coroutines.delay

/** Duración de cada paso del tren (una columna por paso). */
internal const val SL_STEP_MS = 28L

/**
 * `sl` animado a pantalla completa: el tren cruza de derecha a izquierda y el overlay se cierra solo.
 * Cualquier tecla, toque o gesto (también atrás) lo cancela; al pausar la app se cierra.
 * Con animaciones apagadas no se abre: queda el tren estático que ya imprimió el comando.
 */
@Composable
fun SlOverlay(
    fontSizeSp: Float,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animEnabled = LocalAnimationsEnabled.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val exitDesc = stringResource(R.string.sl_exit_desc)
    ExitOnPause(onExit)

    if (!animEnabled) {
        LaunchedEffect(Unit) { onExit() }
        return
    }

    val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = fontSizeSp.sp, lineHeight = fontSizeSp.sp * 1.15f, color = Color(0xFFE6E6E6))
    val measurer = rememberTextMeasurer()
    val charW = remember(fontSizeSp) { measurer.measure("M", style).size.width.coerceAtLeast(1) }
    var step by remember { mutableIntStateOf(0) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e -> if (e.type == KeyEventType.KeyDown) { onExit(); true } else false }
            .exitOnAnyPointer(onExit)
            .semantics {
                role = Role.Button
                contentDescription = exitDesc
                onClick(label = exitDesc) { onExit(); true }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val columns = (widthPx / charW).toInt().coerceAtLeast(1)
        LaunchedEffect(columns) {
            keyboard?.hide()
            runCatching { focus.requestFocus() }
            val total = SlFrames.steps(columns)
            for (s in 0 until total) {
                step = s
                delay(SL_STEP_MS)
            }
            onExit()
        }
        BasicText(text = SlFrames.frame(columns, step).joinToString("\n"), style = style, softWrap = false, maxLines = SlFrames.HEIGHT)
    }
}
