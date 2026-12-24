// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.api.TerminalSettings

/** One line with the current choices, so the landing page answers before you enter a section. */
internal object StudioSummary {
    fun of(page: StudioPage, s: TerminalSettings, theme: String, accent: String, profile: String?): String = when (page) {
        StudioPage.Look -> "Acento $accent, tema $theme"
        StudioPage.Mobile -> "Iconos en modo ${MotionStyle.of(s).title}"
        StudioPage.Type -> "Letra de " +
            "%.1f".format(java.util.Locale.ROOT, s.fontSizeSp).removeSuffix(".0").replace('.', ',') + " sp, prompt " +
            if (s.promptStyle == "corto") "corto" else "largo"
        StudioPage.General -> if (s.anim) "Animaciones activadas" else "Sin animaciones"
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
