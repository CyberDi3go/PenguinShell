// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

/** Reassert the hidden bars after a handled Back, including predictive Back. */
@Composable
internal fun rememberRestoreLauncherBars(): () -> Unit {
    val host = if (LocalInspectionMode.current) null else LocalActivity.current as? MainActivity
    return remember(host) { if (host != null) host::requestBarRestore else ({}) }
}

/** A Compose dialog has its own window, which can otherwise reveal both bars. */
@Composable
internal fun LauncherDialogBars() {
    if (LocalInspectionMode.current) return
    val host = LocalActivity.current as? MainActivity ?: return
    val dialog = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    DisposableEffect(host, dialog) {
        host.applyDialogBars(dialog)
        onDispose { host.requestBarRestore() }
    }
}
