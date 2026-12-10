/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * 1.2.13: clave de app. Perfil principal: el paquete tal cual. Perfil de trabajo (LauncherApps):
 * `paquete@serie` (serie del usuario de UserManager) y etiqueta con « (work)». Lógica pura.
 */
object AppKey {
    const val WORK_SUFFIX = " (work)"
 // `paquete[/actividad][@serie]`. La actividad solo va cuando un paquete tiene varios
 // iconos (p. ej. Teléfono y Contactos en el mismo paquete): el primero sigue siendo el paquete.
    private val KEY = Regex("^([A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+)(?:/([A-Za-z0-9_$]+(?:\\.[A-Za-z0-9_$]+)*))?(?:@(\\d{1,10}))?$")

    data class Parts(val pkg: String, val serial: Long?, val activity: String? = null)

    fun of(pkg: String, serial: Long?, activity: String? = null): String =
        pkg + (activity?.let { "/$it" } ?: "") + (serial?.let { "@$it" } ?: "")

    fun parse(key: String): Parts? {
        val m = KEY.matchEntire(key.trim()) ?: return null
        return Parts(m.groupValues[1], m.groupValues[3].toLongOrNull(), m.groupValues[2].ifEmpty { null })
    }

    fun isValid(key: String): Boolean = key.length <= 255 && parse(key) != null
}
