/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.safemode

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.cyberdi3go.penguinshell.R
import io.github.cyberdi3go.penguinshell.ui.components.TermButton
import io.github.cyberdi3go.penguinshell.ui.components.TermLabel
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalTheme

/** Modo a prueba de fallos: solo dos botones grandes, sin cargar el motor. */
@Composable
fun SafeModeScreen(
    theme: TerminalTheme,
    reason: String,
    onRestart: () -> Unit,
    onExitToAndroid: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
            TermLabel(
                stringResource(R.string.safe_mode_title), theme,
                color = theme.error, size = 22, bold = true,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(12.dp))
            TermLabel(reason, theme, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Spacer(Modifier.height(8.dp))
            TermLabel(stringResource(R.string.safe_mode_body), theme, color = theme.dim)
            Spacer(Modifier.height(32.dp))
            TermButton(
                text = stringResource(R.string.safe_mode_restart),
                theme = theme,
                onClick = onRestart,
                big = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            TermButton(
                text = stringResource(R.string.safe_mode_exit),
                theme = theme,
                onClick = onExitToAndroid,
                big = true,
                color = theme.error,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Pantalla de primer arranque (preparando el rootfs). Solo UI: LOGICA la alimenta.
 * @param progress 0..1, o null para progreso indeterminado.
 */
@Composable
fun FirstRunScreen(
    theme: TerminalTheme,
    status: String,
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.first_run_title)
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
            TermLabel(label, theme, color = theme.prompt, size = 18, bold = true, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(16.dp))
            val transition = rememberInfiniteTransition(label = "firstRun")
            val sweep by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
                label = "sweep",
            )
            val p = progress?.coerceIn(0f, 1f)
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .semantics {
                        contentDescription = label
                        if (p != null) progressBarRangeInfo = ProgressBarRangeInfo(p, 0f..1f)
                        else progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                    },
            ) {
                drawRect(theme.dim.copy(alpha = 0.4f))
                if (p != null) {
                    drawRect(theme.foreground, size = Size(size.width * p, size.height))
                } else {
                    val w = size.width * 0.25f
                    drawRect(theme.foreground, topLeft = Offset((size.width + w) * sweep - w, 0f), size = Size(w, size.height))
                }
            }
            Spacer(Modifier.height(12.dp))
            val pct = p?.let { " ${(it * 100).toInt()} %" } ?: ""
            TermLabel(status + pct, theme, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}
