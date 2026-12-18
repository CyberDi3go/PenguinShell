// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize

/** A hidden status bar and the temporary shade must not be physical walls.
 * Keep actual navigation, window caption, IME and horizontal/bottom clearances. */
internal object MobileViewport {
    fun reachesTop(showStatus: Boolean, searchField: Boolean) = !showStatus && !searchField

    fun layout(
        safe: WindowInsets, caption: WindowInsets, status: WindowInsets, navigation: WindowInsets,
        showStatus: Boolean, hideNavigation: Boolean, reachesTop: Boolean
    ): WindowInsets {
        val fixed = if (hideNavigation) caption else caption.union(navigation)
        val visible = if (showStatus) safe.union(status) else safe
        return padding(visible.union(fixed), fixed, reachesTop)
    }

    fun padding(regular: WindowInsets, reserved: WindowInsets, reachesTop: Boolean): WindowInsets =
        if (reachesTop) regular.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom).union(reserved)
        else regular

    /** Android reports cutouts in window pixels. Exclude only the part that
     * intersects the icon canvas. Side cutouts are handled by layout padding. */
    fun cameras(rects: List<IntRect>, topInset: Int, origin: IntOffset, size: IntSize): FloatArray? {
        if (topInset <= 0 || rects.isEmpty() || size.width <= 0 || size.height <= 0) return null
        val out = FloatArray(rects.size * 4)
        var at = 0
        for (r in rects) {
            if (r.top >= topInset || r.bottom <= 0) continue
            val l = (r.left - origin.x).coerceAtLeast(0)
            val t = (r.top - origin.y).coerceAtLeast(0)
            val right = (r.right - origin.x).coerceAtMost(size.width)
            val bottom = (r.bottom - origin.y).coerceAtMost(size.height)
            if (l >= right || t >= bottom) continue
            out[at++] = l.toFloat()
            out[at++] = t.toFloat()
            out[at++] = right.toFloat()
            out[at++] = bottom.toFloat()
        }
        return when(at) {
            0 -> null
            out.size -> out
            else -> out.copyOf(at)
        }
    }
}
