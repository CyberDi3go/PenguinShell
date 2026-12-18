// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell

/** A mobile overlay has the same black status-bar backdrop as the app drawer. */
internal data class LauncherBars(
    val statusVisible: Boolean,
    val navigationVisible: Boolean,
    val darkNavigationIcons: Boolean
) {
    val hidesAny: Boolean get() = !statusVisible || !navigationVisible

    companion object {
        fun forScreen(desktop: Boolean, mobile: Boolean, hideNavigation: Boolean, lightTheme: Boolean, showStatus: Boolean = true) =
            LauncherBars(mobile && !desktop && showStatus, !desktop && !hideNavigation, !mobile && !desktop && lightTheme)
    }
}

/**
 * Back can dismiss the keyboard or reveal the bars without a focus/lifecycle
 * change. React to edges only. Android may keep bars visible in multi-window
 * or during a gesture, and repeated insets must not start a hide/layout loop.
 */
internal class LauncherBarRecovery {
    private var exposedStatus = false
    private var exposedNavigation = false
    private var keyboardOpen = false

    fun onInsets(bars: LauncherBars, status: Boolean, navigation: Boolean, ime: Boolean): Boolean {
        val nextStatus = status && !bars.statusVisible
        // The IME owns the navigation area while it is on screen.
        val nextNavigation = navigation && !bars.navigationVisible && !ime
        val restore = (nextStatus && !exposedStatus) || (nextNavigation && !exposedNavigation) ||
            (keyboardOpen && !ime && bars.hidesAny)
        exposedStatus = nextStatus
        exposedNavigation = nextNavigation
        keyboardOpen = ime
        return restore
    }
}
