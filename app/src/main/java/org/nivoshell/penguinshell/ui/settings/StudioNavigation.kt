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
    Mobile("Móvil", "Iconos, movimiento, gestos y widgets", "táctil flotantes gravedad minimalistas ahorro oled interfaz móvil"),
    Look("Aspecto", "Estilos, color, cristal y pantalla",
        "estilos apariencia color de acento cristal blur desenfoque transparencia animaciones rotación vibración barras"),
    Type("Terminal", "Temas, texto, prompt y monitor CRT",
        "teclado fuente tamaño letra prompt usuario equipo líneas navegación historial sugerencias identidad gestos " +
            "temas paleta editor personalizar monitor CRT líneas CRT barrido intensidad velocidad efectos aurora foto fotos"),
    Apps("Aplicaciones", "Orden, favoritas y ocultas", "abrir ordenar fijar apps recientes frecuentes"),
    Linux("Linux", "Debian, Xfce y copias de seguridad", "sesión red reposo importar exportar documentos zip escritorio backup"),
    Documents("Archivos", "Intercambio y verificación SHA-256", "android hash verificar importar exportar"),
    Profiles("Perfiles y copia", "Cambiar de perfil, guardar y restablecer",
        "trabajo horario ajustes en un archivo configuración fábrica deshacer");

    private val index = AppMatcher.norm("$title $detail $keywords")
    val hasSearch get() = this == Home || this == Apps
    fun available(full: Boolean) = when (this) {
        Home -> false
        Mobile, Linux, Documents -> full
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
internal enum class StudioTab(val page: StudioPage, val title: String, vararg val sections: StudioSection) {
    Icons(StudioPage.Mobile, "Iconos", StudioSection.Icons),
    Motion(StudioPage.Mobile, "Movimiento", StudioSection.Motion),
    Gestures(StudioPage.Mobile, "Gestos", StudioSection.Gestures),
    Drawer(StudioPage.Mobile, "Cajón", StudioSection.Drawer),
    Scene(StudioPage.Mobile, "Fondo", StudioSection.Wallpaper, StudioSection.HomeScene),
    Widgets(StudioPage.Mobile, "Widgets", StudioSection.Widgets),

    Styles(StudioPage.Look, "Estilos", StudioSection.Styles),
    Colors(StudioPage.Look, "Color y cristal", StudioSection.Menus),
    Display(StudioPage.Look, "Pantalla", StudioSection.Display),

    Themes(StudioPage.Type, "Temas", StudioSection.Themes, StudioSection.Custom),
    Backdrop(StudioPage.Type, "Fondo", StudioSection.Background, StudioSection.Crt),
    Reading(StudioPage.Type, "Texto", StudioSection.Reading),
    Input(StudioPage.Type, "Escritura", StudioSection.Input),
    Identity(StudioPage.Type, "Prompt", StudioSection.Identity),

    Session(StudioPage.Linux, "Sesión", StudioSection.Session),
    Files(StudioPage.Linux, "Carpeta personal", StudioSection.Files),
    Backup(StudioPage.Linux, "Copia completa", StudioSection.Backup),

    Profiles(StudioPage.Profiles, "Perfiles", StudioSection.Profiles),
    Schedule(StudioPage.Profiles, "Horario", StudioSection.Schedule),
    File(StudioPage.Profiles, "Archivo", StudioSection.SettingsFile),
    Reset(StudioPage.Profiles, "Restablecer", StudioSection.Reset);

    companion object {
        fun on(page: StudioPage) = entries.filter { it.page == page }
        fun of(section: StudioSection?) = section?.let { entries.firstOrNull { tab -> it in tab.sections } }
    }
}
