/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * Android no deja a apps sin root abrir sockets netlink, así que `ip` y `ss` de iproute2
 * fallan con «Cannot bind netlink socket: Permission denied». Se añade una línea breve, una sola
 * vez por sesión (proceso). Lógica pura, sin E/S ni telemetría.
 * No se menciona `ifconfig`: no se ha podido comprobar que funcione dentro de proot.
 */
object NetlinkHint {
    const val MARKER = "Cannot bind netlink socket: Permission denied"
    const val TEXT = "penguin: Android no deja usar netlink sin root, por eso ip addr y ss no funcionan aquí."

    @Volatile private var shown = false

    /** true si [lines] contiene el error de netlink y el aviso aún no se ha mostrado en esta sesión. */
    @Synchronized
    fun shouldShow(lines: List<String>): Boolean {
        if (shown) return false
        if (lines.none { it.contains(MARKER) }) return false
        shown = true
        return true
    }
}
