/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.safemode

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.nivoshell.penguinshell.R
import org.nivoshell.penguinshell.ui.components.TermButton
import org.nivoshell.penguinshell.ui.components.TermLabel
import org.nivoshell.penguinshell.ui.theme.TerminalTheme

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
