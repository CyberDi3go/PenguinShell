/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

import org.nivoshell.penguinshell.api.LinuxPhase
import org.nivoshell.penguinshell.api.LinuxShellState
import org.nivoshell.penguinshell.api.PackageInstall

/**
 * una sola línea discreta encima del prompt mientras Linux arranca,
 * hay órdenes encoladas o se instalan los paquetes. null = no se pinta nada. Solo texto fijo
 * (el mensaje de fallo de LÓGICA se sanea y se acorta).
 */
object LinuxStatusLine {
    const val STARTING = "arrancando…"
    const val INSTALLING = "instalando los paquetes recomendados…"
    const val INSTALL_WAITING = "paquetes recomendados: se instalan en el próximo arranque de Linux"
    const val FAILED_PREFIX = "paquetes recomendados sin instalar: "
    const val FAILED_SUFFIX = " (se volverán a ofrecer)"
    const val MAX_MSG = 120

    fun text(s: LinuxShellState): String? {
        when (val p = s.packageInstall) {
            PackageInstall.Running -> return INSTALLING
            is PackageInstall.Failed -> return FAILED_PREFIX + clean(p.message) + FAILED_SUFFIX
            else -> Unit
        }
        if (s.phase == LinuxPhase.STARTING) return if (s.queued > 0) "$STARTING (${s.queued} en cola)" else STARTING
        if (s.queued > 0) return "${s.queued} en cola"
        if (s.packageInstall == PackageInstall.Queued) return INSTALL_WAITING
        return null
    }

    private fun clean(m: String): String =
        org.nivoshell.penguinshell.ui.terminal.PromptText.sanitize(m, MAX_MSG).ifEmpty { "error" }
}
