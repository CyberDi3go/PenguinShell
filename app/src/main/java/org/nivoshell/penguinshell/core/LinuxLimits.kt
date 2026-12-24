/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/** límites reales de proot, para `linux limits`, `tl-limits` y los avisos de bash. */
object LinuxLimits {
    val LINES = listOf(
        "Debian funciona con proot como una app normal de Android: sin root en el móvil y sin módulos del núcleo.",
        "Sin systemd: systemctl, service y journalctl no funcionan. Arranca los programas directamente (por ejemplo 'tmux' o 'python3 -m http.server 8080').",
        "Sin puertos por debajo de 1024: los servidores tienen que escuchar en el 1024 o más (por ejemplo 8080 o 2222).",
        "sudo da root solo dentro de Debian (ficheros, apt), no el root real del núcleo: ni mount, ni iptables, ni sockets en bruto.",
        "ping y traceroute pueden fallar si Android no deja usar ICMP a las apps; prueba 'red web equipo', 'curl -I' o 'nc -vz equipo puerto'.",
        "nmap funciona con conexiones TCP ('nmap -sT'); los análisis SYN y de sistema necesitan sockets en bruto y fallan.",
        "Android no deja ver los procesos de otras apps ni el uso total del procesador: htop, btop y top son los de Debian, ven tus programas de Linux y miden el procesador por el tiempo que descansa cada núcleo; si el móvil no lo enseña, solo cuentan lo que gastan PenguinShell y Debian.",
        "Las sesiones siguen mientras usas otras apps (servicio en primer plano); aun así, Android puede pararlas en reposo profundo.",
        "Carpeta compartida: /mnt/shared es la carpeta de la app Android/data/<app>/files/shared (por USB o con la app Archivos); sin permiso de almacenamiento.",
    )

    val TEXT: String get() = LINES.joinToString("\n")

    private val SAFE_TEXT = Regex("[\\x20-\\x7EáéíóúüñÁÉÍÓÚÜÑ¿¡]*")

 /** Script /usr/local/bin/tl-limits (sin interpolar nada del usuario). */
    fun script(): String {
        require(LINES.all { SAFE_TEXT.matches(it) && '\'' !in it.replace("'", "") })
        val body = LINES.joinToString("\n") { "printf '%s\\n' '" + it.replace("'", "'\\''") + "'" }
        return "#!/bin/sh\n# PenguinShell: límites de proot.\n$body\n"
    }
}
