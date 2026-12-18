// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

/** One decision per cold launch. Resuming, unlocking and rotating are not launches. */
internal class LaunchPolicy(private var requested: Boolean, private val interrupted: Boolean) {
    enum class Action { WAIT, STAY, OPEN, RECOVER }

    fun cancel() { requested = false }

    fun next(ready: Boolean, visible: Boolean, idle: Boolean): Action {
        if (!requested) return Action.STAY
        if (!ready || !visible) return Action.WAIT
        requested = false
        return when {
            !idle -> Action.STAY
            interrupted -> Action.RECOVER
            else -> Action.OPEN
        }
    }

    companion object {
        fun enabled(full: Boolean, selected: String?) = full && selected == "xfce"
    }
}
