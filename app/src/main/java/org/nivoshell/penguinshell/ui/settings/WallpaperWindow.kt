// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/**
 * Shows the wallpaper of Android behind this window. The system composes it, so photos and
 * live wallpapers work without reading them. The window is opaque again as soon as it is not needed.
 */
@Composable
internal fun WallpaperWindow(show: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, show) {
        val window = view.context.activity()?.window
        if (!show || window == null) return@DisposableEffect onDispose { }
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        // Another launcher may have left it scrolled to one side.
        view.windowToken?.let { token ->
            runCatching { WallpaperManager.getInstance(view.context).setWallpaperOffsets(token, .5f, .5f) }
        }
        onDispose {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        }
    }
}
