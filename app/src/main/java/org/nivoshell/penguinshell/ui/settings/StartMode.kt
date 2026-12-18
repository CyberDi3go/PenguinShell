// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

/** Device-local start surface. Unknown data never starts Linux or captures input. */
internal enum class StartMode(val token: String, val title: String) {
    TERMINAL("terminal","Terminal"), MOBILE("mobile","Móvil"), XFCE("xfce","Xfce");

    companion object {
        fun decode(full: Boolean, token: String?): StartMode =
            if (full) entries.firstOrNull { it.token == token } ?: TERMINAL else TERMINAL

        private val literal = Regex("""(?:m[oó]vil|oled|interfaz[ \t]+m[oó]vil)""", RegexOption.IGNORE_CASE)
        fun isMobileCommand(raw: String): Boolean =
            raw.length <= 64 && literal.matches(raw.trim(' ', '\t'))
    }
}
