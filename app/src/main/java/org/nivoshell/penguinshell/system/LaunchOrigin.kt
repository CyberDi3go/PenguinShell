// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.system

import android.app.ActivityOptions
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import java.util.concurrent.atomic.AtomicReference

/**
 * Where the icon of the next app is, so that Android can grow the new window
 * out of it. It belongs to a single key and a single launch. An app opened any
 * other way, such as from the terminal, uses the system animation.
 */
internal class LaunchOrigin private constructor(
    private val key: String, val bounds: Rect, val options: Bundle?, private val at: Long
) {
    companion object {
        private const val LIFETIME = 2_000L
        private val next = AtomicReference<LaunchOrigin?>()

        /** Main thread. [icon] is in the coordinates of [view]. */
        fun set(key: String, view: View, icon: Rect) {
            next.set(null)
            if (icon.isEmpty || !view.isAttachedToWindow) return
            val pos = IntArray(2)
            view.getLocationOnScreen(pos)
            val options = runCatching {
                ActivityOptions.makeClipRevealAnimation(view, icon.left, icon.top, icon.width(), icon.height()).toBundle()
            }.getOrNull()
            next.set(LaunchOrigin(key, Rect(icon).apply { offset(pos[0], pos[1]) }, options, SystemClock.uptimeMillis()))
        }

        /** Any thread. Whatever was pending is used up, even by another key. */
        fun take(key: String): LaunchOrigin? = next.getAndSet(null)?.takeIf {
            it.key == key && SystemClock.uptimeMillis() - it.at < LIFETIME
        }
    }
}
