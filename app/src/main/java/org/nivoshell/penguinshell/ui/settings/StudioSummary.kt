// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.api.TerminalSettings

/** One line with the current choices, so the landing page answers before you enter a section. */
internal object StudioSummary {
    fun of(page: StudioPage, s: TerminalSettings, theme: String, accent: String, profile: String?): String = when (page) {
        StudioPage.Mobile -> "Iconos de ${s.mobileIconSize} dp en modo ${MotionStyle.of(s).title}"
        StudioPage.Look -> "Acento $accent" + if (s.anim) "" else ", sin animaciones"
        StudioPage.Type -> "$theme, letra de " +
            "%.1f".format(java.util.Locale.ROOT, s.fontSizeSp).removeSuffix(".0").replace('.', ',') + " sp"
        StudioPage.Apps -> (when (s.favorites.size) {
            0 -> "Sin favoritas"
            1 -> "1 favorita"
            else -> "${s.favorites.size} favoritas"
        }) + when (s.appSort) {
            "recent" -> ", recientes primero"
            "frequent" -> ", frecuentes primero"
            else -> ", por nombre"
        }
        StudioPage.Profiles -> if (profile == null) "Guarda y cambia tu configuración" else "Usas $profile"
        else -> page.detail
    }
}
