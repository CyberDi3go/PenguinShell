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
    const val GROUP_LINE = "line"
    const val GROUP_FAV = "favorites"
    const val GROUP_UI = "terminal"
    const val GROUP_CMD = "commands"

    /** Órdenes habituales del motor de LÓGICA. Si cambia alguna, actualizar esta lista. */
    val common: List<PaletteEntry> = listOf(
        PaletteEntry("help", "List commands"),
        PaletteEntry("apps", "Installed apps"),
        PaletteEntry("open", "Open an app", needsArgs = true),
        PaletteEntry("shortcuts", "App shortcuts", needsArgs = true),
        PaletteEntry("hide", "Hide an app (no args: list hidden)", needsArgs = true),
        PaletteEntry("unhide", "Show a hidden app again", needsArgs = true),
        PaletteEntry("servidores", "Servidores: SSH, estado y resumen"),
        PaletteEntry("ordenes", "Órdenes favoritas"),
        PaletteEntry("red", "Ping, DNS, puertos, certificados y web", needsArgs = true),
        PaletteEntry("fastfetch", "Device info"),
        PaletteEntry("btop", "Modern btop++ monitor"),
        PaletteEntry("htop", "Classic htop monitor"),
        PaletteEntry("cmatrix", "Matrix rain"),
        PaletteEntry("pipes", "Animated pipes (pipes.sh)"),
        PaletteEntry("cbonsai", "Procedural ASCII bonsai"),
        PaletteEntry("tty-clock", "Block digital clock"),
        PaletteEntry("notif", "Notification history"),
        PaletteEntry("battery", "Battery status"),
        PaletteEntry("theme", "Switch theme", needsArgs = true),
        PaletteEntry("set", "View or change a setting", needsArgs = true),
        PaletteEntry("history", "Command history"),
        PaletteEntry("man", "Command manual", needsArgs = true),
        PaletteEntry("clear", "Clear screen"),
        PaletteEntry("notify", "Local notification", needsArgs = true),
        PaletteEntry("qr", "Generate QR from text"),
        PaletteEntry("doctor", "System diagnostics"),
        PaletteEntry("exit", "Exit to another launcher"),
    )

    /** Entradas de la UI (sin orden propia en el motor, salvo `settings`). */
    fun uiEntries(): List<PaletteEntry> = listOf(
        PaletteEntry("settings", "Settings", kind = PaletteKind.UiAction, group = GROUP_UI),
        PaletteEntry("Ctrl+R", "Search history", kind = PaletteKind.UiAction, group = GROUP_UI),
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
