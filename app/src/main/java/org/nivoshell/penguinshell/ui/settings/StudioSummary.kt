// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.api.TerminalSettings

/** One line with the current choices, so the landing page answers before you enter a section. */
internal object StudioSummary {
    fun of(page: StudioPage, s: TerminalSettings, theme: String, accent: String, profile: String?): String = when (page) {
        StudioPage.Mobile -> "Iconos de ${s.mobileIconSize} dp · " + (if (s.mobileGravity) "con gravedad" else "flotando")
        StudioPage.Apps -> (when (s.favorites.size) {
            0 -> "Sin favoritas"
            1 -> "1 favorita"
            else -> "${s.favorites.size} favoritas"
        }) + " · " + when (s.appSort) {
            "recent" -> "recientes primero"
            "frequent" -> "frecuentes primero"
            else -> "orden por nombre"
        }
        StudioPage.Type -> "Letra de ${"%.1f".format(java.util.Locale.ROOT, s.fontSizeSp).removeSuffix(".0").replace('.', ',')} sp · " +
            (if (s.promptStyle == "corto") "prompt corto" else "prompt largo")
        StudioPage.Look -> "$theme en uso"
        StudioPage.Wall -> "Acento $accent" + (if (s.anim) " · con animaciones" else " · sin animaciones")
        StudioPage.Profiles -> if (profile == null) page.detail else "Perfil $profile"
        else -> page.detail
    }
}
