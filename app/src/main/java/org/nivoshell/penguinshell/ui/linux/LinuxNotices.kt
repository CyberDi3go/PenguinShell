/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

/**
 * avisos cortos de Linux bajo demanda y textos de ayuda de la UI.
 * Textos visibles en inglés. LÓGICA decide cuándo arranca o se para; la UI solo los pinta.
 */
object LinuxNotices {
    const val STARTING = "Arrancando Linux…"
    const val STOPPED_IDLE = "Linux parado (sin uso)"
    const val STOPPED = "Linux parado"

 /** «Starting Linux…» solo si el arranque tarda más de esto. */
    const val START_NOTICE_DELAY_MS = 1_000L

    fun shouldShowStarting(elapsedMs: Long): Boolean = elapsedMs > START_NOTICE_DELAY_MS

 /**
 * Linux se para en silencio (inactividad, `exit`, cierre). Solo un fallo real deja una línea,
 * porque ahí sí aporta saber que la sesión se ha caído.
 */
    fun stopNotice(crashed: Boolean): String? = if (crashed) STOPPED else null
}

object LinuxHelpTexts {
 /** Paquetes del ofrecimiento único (instalaciones existentes). */
    val OFFER_PACKAGES = listOf("bash-completion", "procps", "libterm-readline-gnu-perl")

    val OFFER_COMMAND = "sudo apt-get install " + OFFER_PACKAGES.joinToString(" ")

    const val OFFER_TITLE = "¿Instalar los paquetes recomendados?"
    val OFFER_BODY =
        "TAB y las herramientas de procesos funcionan mejor con estos paquetes: " +
            OFFER_PACKAGES.joinToString(", ") + ". No se instala nada si no lo confirmas. " +
            "Si aceptas, se instalan la próxima vez que arranque Linux. " +
            "Si dices que no, no se volverá a preguntar; siempre puedes escribir:\n" + OFFER_COMMAND
    const val OFFER_YES = "Instalar"
    const val OFFER_NO = "No, gracias"

    val ROOT = listOf(
        "Root: escribe 'sudo -i' y la contraseña de tu usuario (se pide en un campo oculto).",
        "'su' y 'su -' hacen lo mismo que 'sudo -i'. Root no tiene contraseña propia.",
        "Aquí root lo es solo dentro de Linux (proot), no en el móvil. No cambia ningún permiso de Android.",
        "El prompt enseña user@equipo:carpeta \$ como usuario y root@equipo:carpeta# como root; 'exit' vuelve.",
    )

    val TAB = listOf(
        "TAB completa órdenes, ficheros y opciones; púlsalo dos veces para verlas todas.",
        "Dentro de un programa en marcha (python, vim, ssh), TAB va a ese programa.",
        "Para completar mejor: $OFFER_COMMAND",
    )

    val SETTINGS = listOf(
        "set hostname <nombre>  letras, cifras y guiones, 1-63, inicial 'android'",
        "set linux idle <min>   para Linux tras 1-30 minutos sin uso (inicial, 5)",
    )
}
