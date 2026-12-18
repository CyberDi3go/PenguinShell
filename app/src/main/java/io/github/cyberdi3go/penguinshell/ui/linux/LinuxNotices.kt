/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

/**
 * avisos cortos de Linux bajo demanda y textos de ayuda de la UI.
 * Textos visibles en inglés. LÓGICA decide cuándo arranca o se para; la UI solo los pinta.
 */
object LinuxNotices {
    const val STARTING = "Starting Linux…"
    const val STOPPED_IDLE = "Linux stopped (idle)"
    const val STOPPED = "Linux stopped"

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

    const val OFFER_TITLE = "Install recommended packages?"
    val OFFER_BODY =
        "TAB completion and process tools work better with these packages: " +
            OFFER_PACKAGES.joinToString(", ") + ". Nothing is installed unless you confirm. " +
            "If you accept, they are installed the next time Linux starts. " +
            "If you say no, you will not be asked again; you can always run:\n" + OFFER_COMMAND
    const val OFFER_YES = "Install"
    const val OFFER_NO = "No, thanks"

    val ROOT = listOf(
        "Root: run 'sudo -i' and type your user password (it is asked in a hidden field).",
        "'su' and 'su -' work the same as 'sudo -i'. Root has no password of its own.",
        "Root here is root only inside Linux (proot), not of the phone. No Android permissions change.",
        "The prompt shows user@host:dir \$ as a user and root@host:dir# as root; 'exit' goes back.",
    )

    val TAB = listOf(
        "TAB completes commands, files and options; press it twice to list all options.",
        "Inside a running program (python, vim, ssh) TAB goes to that program.",
        "Better completion: $OFFER_COMMAND",
    )

    val SETTINGS = listOf(
        "set hostname <name>   letters, digits and hyphens, 1-63, default 'android'",
        "set linux idle <min>  stop Linux after 1-30 idle minutes (default 5)",
    )
}
