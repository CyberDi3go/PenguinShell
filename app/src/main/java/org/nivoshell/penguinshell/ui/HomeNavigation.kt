// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui

import android.content.Intent
import org.nivoshell.penguinshell.ui.settings.StartMode

/** Explicit Android Home requests are repeatable. Cold starts belong to LaunchPolicy. */
internal object HomeNavigation {
    fun isHome(action: String?, categories: Set<String>?, flags: Int): Boolean =
        action == Intent.ACTION_MAIN && categories?.contains(Intent.CATEGORY_HOME) == true &&
            flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0

    // On disposal BasicTextField can report the previous text one last time
    // with composition cleared. Allow it to finish an unchanged draft only.
    fun acceptsEditorChange(current: String, incoming: String, mobile: Boolean, desktop: Boolean) =
        (!mobile && !desktop) || current == incoming

    enum class Action { WAIT, TERMINAL, MOBILE, SHOW_XFCE, START_XFCE }

    fun resolve(preferred: StartMode, ready: Boolean, desktopActive: Boolean): Action {
        if (!ready) return Action.WAIT
        return when (preferred) {
            StartMode.TERMINAL -> Action.TERMINAL
            StartMode.MOBILE -> Action.MOBILE
            StartMode.XFCE -> if (desktopActive) Action.SHOW_XFCE else Action.START_XFCE
        }
    }
}
