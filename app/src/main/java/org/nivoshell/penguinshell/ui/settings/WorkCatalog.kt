// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.ui.desktop.DesktopCommand

internal enum class WorkPage(val label: String, val command: String) {
    Apps("Apps", "apps"), Notes("Notas", "notas"), Tools("Cálculo", "calculo"), Output("Salida", "salida"),
    Files("Archivos", "archivos"), Verify("Verificar", "verificar");

    val privateContent: Boolean get() = this == Notes || this == Output || this == Files || this == Verify

    companion object {
        // Keep the five original keyboard destinations. Verification is a
        // direct entry into Files, not a second file browser.
        val shortcuts = listOf(Apps, Notes, Tools, Output, Files)
        // Only local, literal launcher commands. Never intercept a shell expression.
        fun parse(line: String): WorkPage? = when (line) {
            "panel" -> Apps
            "panel cálculo" -> Tools
            else -> entries.firstOrNull { line == "panel " + it.command }
        }
    }
}

/** Fixed desktop verbs. No path, package, search text or clipboard content is sent to Debian. */
internal enum class WorkLinux(val title: String, val verb: String, val detail: String) {
    Files("Archivos", "archivos", "Thunar · Carpeta personal"),
    Console("Terminal", "terminal", "Consola de Xfce"),
    Writer("Writer", "writer", "LibreOffice · Texto"),
    Calc("Calc", "calc", "LibreOffice · Hojas de cálculo"),
    Editor("Editor", "editor", "Mousepad · Texto plano"),
    Docs("Documentos", "documentos", "Thunar"),
    Downloads("Descargas", "descargas", "Thunar"),
    Desktop("Escritorio", "escritorio", "Thunar"),
    Slides("Impress", "impress", "LibreOffice · Presentaciones"),
    Draw("Draw", "draw", "LibreOffice · Dibujo"),
    Pdf("PDF", "pdf", "Visor de documentos"),
    Images("Fotos", "fotos", "Visor de imágenes"),
    Search("Buscar", "buscar", "Buscador de aplicaciones"),
    Tasks("Procesos", "procesos", "Administrador de tareas"),
    Calculator("Calculadora", "calculadora", "Calculadora de escritorio"),
    Settings("Ajustes", "ajustes", "Configuración de Xfce"),
    Admin("Administración", "administrar", "Servidores, redes y herramientas"),
    Ssh("SSH", "ssh", "Conectar a un servidor"),
    Sound("Sonido", "sonido", "Instalar o activar el audio de Xfce");

    val target: String get() = checkNotNull(DesktopCommand.target(verb))
    private val words = AppMatcher.norm("linux xfce debian $title $detail").split(" ")
    companion object {
        fun find(normalized: String): List<WorkLinux> {
            if (normalized.isEmpty()) return entries
            val terms = normalized.split(" ").filter { it.isNotEmpty() }
            return entries.filter { entry -> terms.all { term -> entry.words.any { it.startsWith(term) } } }
        }
    }
}

/** Navigation is keyed by destination, never by a list position that could have changed since key-down. */
internal data class WorkPick(val query: String, val id: String) {
    companion object {
        fun move(query: String, ids: List<String>, current: WorkPick?, down: Boolean): WorkPick? {
            if (ids.isEmpty()) return null
            val index = if (current?.query == query) ids.indexOf(current.id) else -1
            val next = when {
                index < 0 -> if (down) 0 else ids.lastIndex
                down -> (index + 1).coerceAtMost(ids.lastIndex)
                else -> (index - 1).coerceAtLeast(0)
            }
            return WorkPick(query, ids[next])
        }
    }
}

internal data class WorkResults(
    val query: String,
    val apps: List<AppMatcher.App>,
    val linux: List<WorkLinux>,
    val favorites: Int
) {
    val ids = buildList {
        addAll(apps.take(favorites).map { it.packageName })
        addAll(linux.map { "linux/" + it.verb })
        addAll(apps.drop(favorites).map { it.packageName })
    }
    fun chosen(pick: WorkPick?): String? = pick?.id?.takeIf { pick.query == query && it in ids }

    companion object {
        fun build(query: String, catalog: VisibleAppIndex?, keys: List<String>, desktop: Boolean): WorkResults {
            val text = AppMatcher.norm(query)
            val apps = catalog?.favoritesFirst(text, keys).orEmpty()
            val pinned = catalog?.favorites(keys).orEmpty().toSet()
            val linux = if (desktop && text.isNotEmpty()) WorkLinux.find(text) else emptyList()
            // The compact strip handles desktop apps before the user types.
            val favorites = if (text.isEmpty()) 0 else apps.takeWhile { it in pinned }.size
            return WorkResults(query, apps, linux, favorites)
        }
    }
}
