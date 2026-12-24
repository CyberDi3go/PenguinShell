// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import java.util.function.Consumer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.os.Build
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

/** Whether the system blurs what lies behind a window. It changes with power saving and developer options. */
@Composable
internal fun windowBlurAvailable(): Boolean {
    if (Build.VERSION.SDK_INT < 31) return false
    val manager = LocalContext.current.let { remember(it) { it.getSystemService(WindowManager::class.java) } } ?: return false
    var available by remember(manager) { mutableStateOf(runCatching { manager.isCrossWindowBlurEnabled }.getOrDefault(false)) }
    DisposableEffect(manager) {
        val listener = Consumer<Boolean> { available = it }
        runCatching { manager.addCrossWindowBlurEnabledListener(listener) }
        onDispose { runCatching { manager.removeCrossWindowBlurEnabledListener(listener) } }
    }
    return available
}

/** Blurs the wallpaper itself while [show] is true, on the phones that allow it. */
@Composable
internal fun WindowBlur(show: Boolean, level: Int) {
    val view = LocalView.current
    DisposableEffect(view, show, level) {
        val window = view.context.activity()?.window
        if (!show || window == null || Build.VERSION.SDK_INT < 31) return@DisposableEffect onDispose { }
        window.attributes = window.attributes.apply { blurBehindRadius = when (level) { 1 -> 45; 2 -> 90; else -> 140 } }
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND) }
    }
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
