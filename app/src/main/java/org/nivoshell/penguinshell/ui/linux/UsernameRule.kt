/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

/**
 * validación en vivo del nombre de usuario del asistente de alta de Linux.
 * Lógica pura, sin autosanitizar. [LinuxUser.RESERVED] en flavor full es privado y no es
 * accesible desde `ui/`; esta lista es la misma más `gnats`, `sshd` y el prefijo `systemd-`.
 */
object UsernameRule {
    const val DEFAULT = "user"
    val PATTERN = Regex("^[a-z_][a-z0-9_-]{0,31}$")

    private val RESERVED = setOf(
        "root", "daemon", "bin", "sys", "sync", "games", "man", "lp", "mail", "news", "uucp", "proxy",
        "www-data", "backup", "list", "irc", "gnats", "_apt", "nobody", "nogroup", "sudo", "adm",
        "staff", "users", "systemd-network", "systemd-timesync", "messagebus", "admin", "sshd",
    )

    enum class Result { OK, EMPTY, INVALID, RESERVED }

    fun isValid(name: String): Boolean = validate(name) == Result.OK

    fun validate(name: String): Result = when {
        name.isEmpty() -> Result.EMPTY
        !PATTERN.matches(name) -> Result.INVALID
        name in RESERVED || name.startsWith("systemd-") -> Result.RESERVED
        else -> Result.OK
    }

 /** Mensaje corto en inglés bajo el campo; null si el nombre vale. */
    fun message(name: String): String? = when (validate(name)) {
        Result.OK -> null
        Result.EMPTY -> "Escribe un nombre de usuario."
        Result.INVALID -> "Usa un nombre en minúsculas (a-z, 0-9, _-, máximo 32)."
        Result.RESERVED -> "Ese nombre está reservado."
    }
}
