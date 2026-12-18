/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.api.LinuxPhase
import io.github.cyberdi3go.penguinshell.api.LinuxShellState
import io.github.cyberdi3go.penguinshell.api.PackageInstall

/**
 * una sola línea discreta encima del prompt mientras Linux arranca,
 * hay órdenes encoladas o se instalan los paquetes. null = no se pinta nada. Solo texto fijo
 * (el mensaje de fallo de LÓGICA se sanea y se acorta).
 */
object LinuxStatusLine {
    const val STARTING = "starting…"
    const val INSTALLING = "installing recommended packages…"
    const val INSTALL_WAITING = "recommended packages: installed on next Linux start"
    const val FAILED_PREFIX = "recommended packages not installed: "
    const val FAILED_SUFFIX = " (will be offered again)"
    const val MAX_MSG = 120

    fun text(s: LinuxShellState): String? {
        when (val p = s.packageInstall) {
            PackageInstall.Running -> return INSTALLING
            is PackageInstall.Failed -> return FAILED_PREFIX + clean(p.message) + FAILED_SUFFIX
            else -> Unit
        }
        if (s.phase == LinuxPhase.STARTING) return if (s.queued > 0) "$STARTING (${s.queued} queued)" else STARTING
        if (s.queued > 0) return "${s.queued} queued"
        if (s.packageInstall == PackageInstall.Queued) return INSTALL_WAITING
        return null
    }

    private fun clean(m: String): String =
        io.github.cyberdi3go.penguinshell.ui.terminal.PromptText.sanitize(m, MAX_MSG).ifEmpty { "error" }
}
