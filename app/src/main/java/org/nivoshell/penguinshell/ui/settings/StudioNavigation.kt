// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.core.AppMatcher

/** Only explicitly entering Hidden may load names from the private list. */
internal enum class AppGroup(val title: String) {
    All("Todas"), Favorites("Favoritas"), Hidden("Ocultas");

    companion object {
        fun from(section: StudioSection?) = when (section) {
            StudioSection.Favorites -> Favorites
            StudioSection.Hidden -> Hidden
            else -> All
        }
    }
}

/** The same destinations drive both navigation and search. The order is the one on the landing page. */
internal enum class StudioPage(val title: String, val detail: String, keywords: String = "") {
    Home("Ajustes", ""),
    Look("Apariencia", "Estilos, fondos, colores y temas",
        "aspecto apariencia tema color de acento cristal blur desenfoque transparencia oled minimalistas " +
            "paleta editor personalizar monitor CRT líneas CRT barrido intensidad velocidad efectos aurora foto fotos"),
    Mobile("Móvil", "Movimiento, gestos, cajón y widgets", "táctil flotantes gravedad ahorro interfaz móvil"),
    Type("Terminal", "Texto, escritura y prompt",
        "teclado fuente tamaño letra usuario equipo líneas navegación historial sugerencias identidad gestos"),
    Apps("Aplicaciones", "Orden, favoritas y ocultas", "abrir ordenar fijar apps recientes frecuentes"),
    Linux("Linux", "Debian, Xfce, archivos y copias de seguridad",
        "sesión red reposo importar exportar documentos zip escritorio backup android hash verificar"),
    General("General", "Animaciones, vibración y barras de Android", "pantalla rotación monitor de rendimiento"),
    Profiles("Perfiles y copia", "Cambiar de perfil, guardar y restablecer",
        "trabajo horario ajustes en un archivo configuración fábrica deshacer");

    private val index = AppMatcher.norm("$title $detail $keywords")
    val hasSearch get() = this == Home || this == Apps
    fun available(full: Boolean) = when (this) {
        Home -> false
        Mobile, Linux -> full
        else -> true
    }

    companion object {
        fun destinations(query: String, full: Boolean, desktop: DesktopShortcut?): List<StudioPage> {
            val q = AppMatcher.norm(query)
            return entries.filter { page ->
                page.available(full) && (q in page.index ||
                    (page == Linux && (desktop == DesktopShortcut.Manage || q == "archivos de linux")))
            }
        }
    }
}

/** One subject per tab. A search result opens the tab that holds its section. */
internal enum class StudioTab(
    val page: StudioPage, val title: String, vararg val sections: StudioSection, val fullOnly: Boolean = false
) {
    // How every mode looks is on this page, and only here.
    Styles(StudioPage.Look, "Estilos", StudioSection.Styles),
    Backdrop(StudioPage.Look, "Fondos", StudioSection.Wallpaper, StudioSection.Background),
    Colors(StudioPage.Look, "Colores", StudioSection.Menus),
    Icons(StudioPage.Look, "Iconos", StudioSection.Icons, fullOnly = true),
    Themes(StudioPage.Look, "Terminal", StudioSection.Themes, StudioSection.Custom, StudioSection.PromptColor, StudioSection.Crt),

    Motion(StudioPage.Mobile, "Movimiento", StudioSection.Motion),
    Gestures(StudioPage.Mobile, "Gestos", StudioSection.Gestures),
    Drawer(StudioPage.Mobile, "Cajón", StudioSection.Drawer),
    Widgets(StudioPage.Mobile, "Widgets", StudioSection.HomeScene, StudioSection.Widgets),

    Reading(StudioPage.Type, "Texto", StudioSection.Reading),
    Input(StudioPage.Type, "Escritura", StudioSection.Input),
    Identity(StudioPage.Type, "Prompt", StudioSection.Identity),

    Session(StudioPage.Linux, "Sesión", StudioSection.Session),
    Files(StudioPage.Linux, "Archivos", StudioSection.Exchange, StudioSection.Verify, StudioSection.Files),
    Backup(StudioPage.Linux, "Copia completa", StudioSection.Backup),

    Display(StudioPage.General, "General", StudioSection.Display),

    Profiles(StudioPage.Profiles, "Perfiles", StudioSection.Profiles),
    Schedule(StudioPage.Profiles, "Horario", StudioSection.Schedule),
    File(StudioPage.Profiles, "Archivo", StudioSection.SettingsFile),
    Reset(StudioPage.Profiles, "Restablecer", StudioSection.Reset);

    companion object {
        fun on(page: StudioPage, full: Boolean) = entries.filter { it.page == page && (full || !it.fullOnly) }
        fun of(section: StudioSection?) = section?.let { entries.firstOrNull { tab -> it in tab.sections } }
    }
}
