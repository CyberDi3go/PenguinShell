// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

internal object PocketLayout {
    const val DEFAULT_TRACKPAD = true
    const val HANDLE_DP = 48
    const val HANDLE_BOTTOM_DP = 17
    // Only the glass shrinks. Each control still has a separate 48 dp hit target.
    const val BAR_HEIGHT_DP = 36
    const val BAR_INSET_DP = (HANDLE_DP - BAR_HEIGHT_DP) / 2
    const val TAB_WIDTH_DP = 20
    const val TAB_HEIGHT_DP = 34

    fun sideWidthDp(keyboard: Boolean) = if (keyboard) 2 * HANDLE_DP else HANDLE_DP

    fun docked(imeBottom: Int, navigationBottom: Int): Boolean =
        imeBottom > navigationBottom.coerceAtLeast(0)

    // The preference is a physical side, independent of the UI language.
    fun corner(left: Boolean): Alignment =
        if (left) AbsoluteAlignment.BottomLeft else AbsoluteAlignment.BottomRight

    data class Bounds(val frame: WindowInsets, val touch: WindowInsets)

    /** Both backgrounds sit at the physical edge. A swipe reservation has visible,
     * tappable pixels. Move just the button centres past that reservation and keep
     * the entire targets out of mandatory gestures. Compose consumes the physical
     * insets first, so a side navigation bar never gets counted twice. */
    fun bounds(navigation: WindowInsets, cutout: WindowInsets,
               mandatory: WindowInsets, gestures: WindowInsets, cameraAbove: Boolean = false): Bounds {
        val safe = navigation.union(mandatory.only(WindowInsetsSides.Vertical))
        val vertical = cutout.only(WindowInsetsSides.Vertical)
        val frame = safe.union(if (cameraAbove) vertical else cutout)
        val centre = (HANDLE_DP / 2).dp
        val gesturePadding = gestures.exclude(WindowInsets(left = centre, right = centre))
        return Bounds(frame, mandatory.union(gesturePadding).only(WindowInsetsSides.Horizontal))
    }

    /** A landscape camera halfway down the edge does not cover the bottom corner.
     * Use the whole safe strip when window coordinates are incomplete or stale. */
    fun cameraAboveHandle(left: Boolean, window: IntSize, camera: IntRect, sideInset: Int,
                          bottomInset: Int, reach: Int): Boolean {
        if (sideInset <= 0 || sideInset >= window.width || reach <= 0 || bottomInset < 0 ||
            camera.width <= 0 || camera.height <= 0 || camera.left < 0 || camera.top < 0 ||
            camera.right > window.width || camera.bottom > window.height) return false
        val far = if (left) camera.right else window.width - camera.left
        return far <= sideInset && camera.bottom < window.height - bottomInset - reach
    }
}
