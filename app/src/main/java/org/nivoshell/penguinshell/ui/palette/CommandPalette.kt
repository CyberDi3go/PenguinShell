/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.palette

import androidx.compose.runtime.Immutable

/** Qué hace una entrada de la paleta al tocarla. */
enum class PaletteKind {
    /** Copia la línea pulsada (siempre la primera si se abrió desde una línea). */
    CopyLine,
    /** Abre una app favorita (`open <fav>`). */
    Favorite,
    /** Acción de la UI: ajustes, buscar en el historial. */
    UiAction,
    /** Orden sin argumentos: se escribe en la línea y se ejecuta con Intro (nunca sola). */
    Command,
    /** Orden que necesita argumentos: se escribe en la línea con un espacio. */
    CommandWithArgs,
}

/** Entrada de la paleta. [command] es la orden equivalente que se enseña a la derecha. */
@Immutable
data class PaletteEntry(
    val command: String,
    val description: String,
    val needsArgs: Boolean = false,
    val kind: PaletteKind = if (needsArgs) PaletteKind.CommandWithArgs else PaletteKind.Command,
    val group: String = "",
)

object PaletteCatalog {
    const val GROUP_LINE = "línea"
    const val GROUP_FAV = "favoritas"
    const val GROUP_UI = "terminal"
    const val GROUP_CMD = "órdenes"

    /** Órdenes habituales del motor de LÓGICA. Si cambia alguna, actualizar esta lista. */
    val common: List<PaletteEntry> = listOf(
        PaletteEntry("help", "Lista de órdenes"),
        PaletteEntry("lsapps", "Apps del móvil"),
        PaletteEntry("open", "Abrir una app", needsArgs = true),
        PaletteEntry("shortcuts", "Accesos directos de una app", needsArgs = true),
        PaletteEntry("hide", "Ocultar una app (sola: ver las ocultas)", needsArgs = true),
        PaletteEntry("unhide", "Vuelve a mostrar una app oculta", needsArgs = true),
        PaletteEntry("servidores", "Servidores: SSH, estado y resumen"),
        PaletteEntry("ordenes", "Órdenes favoritas"),
        PaletteEntry("red", "Ping, DNS, puertos, certificados y web", needsArgs = true),
        PaletteEntry("fastfetch", "Resumen del sistema"),
        PaletteEntry("btop", "Monitor moderno btop++"),
        PaletteEntry("htop", "Monitor clásico htop"),
        PaletteEntry("cmatrix", "Lluvia de Matrix"),
        PaletteEntry("pipes", "Tuberías animadas (pipes.sh)"),
        PaletteEntry("cbonsai", "Bonsái ASCII al azar"),
        PaletteEntry("tty-clock", "Reloj digital de bloques"),
        PaletteEntry("notif", "Historial de notificaciones"),
        PaletteEntry("buscar", "Buscar un texto en la salida", needsArgs = true),
        PaletteEntry("copiar", "Copiar la salida de la última orden"),
        PaletteEntry("battery", "Estado de la batería"),
        PaletteEntry("theme", "Cambiar de tema", needsArgs = true),
        PaletteEntry("set", "Ver o cambiar un ajuste", needsArgs = true),
        PaletteEntry("history", "Historial de órdenes"),
        PaletteEntry("man", "Manual de una orden", needsArgs = true),
        PaletteEntry("clear", "Limpiar la pantalla"),
        PaletteEntry("qr", "Crear un QR con un texto"),
        PaletteEntry("doctor", "Diagnóstico del sistema"),
        PaletteEntry("exit", "Salir a otro launcher"),
    )

    /** Entradas de la UI (sin orden propia en el motor, salvo `settings`). */
    fun uiEntries(): List<PaletteEntry> = listOf(
        PaletteEntry("settings", "Ajustes", kind = PaletteKind.UiAction, group = GROUP_UI),
        PaletteEntry("Ctrl+R", "Buscar en el historial", kind = PaletteKind.UiAction, group = GROUP_UI),
    )

    /**
     * Orden: «Copiar esta línea» (si se abrió desde una línea), favoritos, ajustes y búsqueda,
     * y el resto de órdenes.
     */
    fun entries(favorites: List<String>, copyLine: String? = null): List<PaletteEntry> = buildList {
        if (copyLine != null) add(PaletteEntry("copy", copyLine, kind = PaletteKind.CopyLine, group = GROUP_LINE))
        favorites.distinct().forEach { add(PaletteEntry("open $it", it, kind = PaletteKind.Favorite, group = GROUP_FAV)) }
        addAll(uiEntries())
        common.forEach { add(it.copy(group = GROUP_CMD)) }
    }.distinctBy { it.kind.name + it.command }

    fun filter(all: List<PaletteEntry>, query: String): List<PaletteEntry> {
        val q = query.trim()
        if (q.isEmpty()) return all
        return all.filter { it.kind == PaletteKind.CopyLine || it.command.contains(q, ignoreCase = true) || it.description.contains(q, ignoreCase = true) }
    }
}
