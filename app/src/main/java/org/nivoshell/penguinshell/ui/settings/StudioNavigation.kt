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

/** The same destinations drive both navigation and search. */
internal enum class StudioPage(val title: String, val detail: String, keywords: String = "") {
    Home("Ajustes", ""),
    Mobile("Móvil", "Iconos, movimiento y pantalla", "táctil flotantes gravedad rotación minimalistas ahorro oled interfaz móvil"),
    Apps("Aplicaciones", "Orden, favoritas y ocultas", "abrir ordenar fijar apps recientes frecuentes"),
    Documents("Archivos", "Intercambio y verificación SHA-256", "android hash verificar importar exportar"),
    Type("Opciones de terminal", "Texto, identidad y gestos",
        "teclado fuente tamaño letra prompt usuario equipo líneas vibración navegación historial sugerencias"),
    Look("Temas", "Colores y diseños propios", "paleta editor personalizar"),
    Wall("Fondo", "Acento, desenfoque y CRT",
        "color de acento cristal blur oscuridad animaciones monitor CRT líneas CRT barrido intensidad velocidad efectos aurora foto fotos"),
    Linux("Linux", "Debian, Xfce y copias de seguridad", "sesión red reposo importar exportar documentos zip escritorio backup");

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
