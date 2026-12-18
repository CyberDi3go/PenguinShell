// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import org.nivoshell.penguinshell.rememberRestoreLauncherBars

/** Back can finish inside Compose without resuming or refocusing the Activity. */
@Composable
internal fun LauncherBackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val restore = rememberRestoreLauncherBars()
    BackHandler(enabled) {
        onBack()
        restore()
    }
}
