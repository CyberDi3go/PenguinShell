/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.api.LinuxStatus
import java.util.Locale

/**
 * modelos puros (JVM) del panel de estado, el selector de distros, los
 * diálogos de seguridad y las copias de seguridad de Linux.
 */
data class LinuxStatusSummary(
    val userLabel: String,
    val networkLabel: String,
    val diskLabel: String,
    val distroLabel: String,
    val sessionLabel: String,
) {
    companion object {
        fun from(status: LinuxStatus?, sessionRunning: Boolean): LinuxStatusSummary =
            if (status == null) {
                LinuxStatusSummary(
                    userLabel = "—",
                    networkLabel = "Unavailable",
                    diskLabel = "—",
                    distroLabel = "Not installed",
                    sessionLabel = if (sessionRunning) "Running" else "Idle",
                )
            } else {
                LinuxStatusSummary(
                    userLabel = status.user ?: "root",
                    networkLabel = if (status.networkOn) "On" else "Off",
                    diskLabel = formatBytes(status.usedBytes),
                    distroLabel = listOf(status.distro, status.version).filter { it.isNotBlank() }.joinToString(" "),
                    sessionLabel = if (sessionRunning) "Running" else "Idle",
                )
            }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val kb = 1024.0
            val mb = kb * 1024.0
            val gb = mb * 1024.0
            return when {
                bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
                bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
                bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
                else -> "$bytes B"
            }
        }
    }
}

/** una distro tal como la expone [io.github.cyberdi3go.penguinshell.api.LinuxProvider.distros]. */
data class DistroItem(
    val id: String,
    val name: String,
    val installed: Boolean,
    val active: Boolean,
    val sizeBytes: Long,
    val sizeLabel: String,
)

object DistroUiModel {
    fun from(info: io.github.cyberdi3go.penguinshell.api.DistroInfo): DistroItem = DistroItem(
        id = info.id,
        name = info.name,
        installed = info.installed,
        active = info.active,
        sizeBytes = info.sizeBytes,
        sizeLabel = if (info.sizeBytes > 0L) LinuxStatusSummary.formatBytes(info.sizeBytes) else "",
    )

    fun from(list: List<io.github.cyberdi3go.penguinshell.api.DistroInfo>): List<DistroItem> = list.map(::from)
}

/** true = descargar e instalar; false = cambiar la distro activa (cierra la sesión). */
data class DistroAction(val item: DistroItem, val install: Boolean)

/** confirmación explícita para comandos peligrosos (Cancelar por defecto). */
data class DangerPrompt(
    val command: String,
    val reason: String,
    val defaultAction: String = SAFE_ACTION,
) {
    companion object {
        const val SAFE_ACTION = "Cancel"
    }
}

/** estado de exportación/importación de copia única (ajustes + home + distro). */
data class FullBackupState(
    val busy: Boolean = false,
    val message: String? = null,
    val pendingImportName: String? = null,
)

/** cuándo pedir confirmación antes de ejecutar. */
object CommandGuard {
 /**
 * En pantalla completa (tecleo crudo) o modo contraseña no se pregunta.
 * se evalúa la línea YA expandida (`!!` y `!$` con [history]).
 */
    fun reason(command: String, hiddenOrRaw: Boolean, history: List<String> = emptyList()): String? {
        if (hiddenOrRaw || command.isBlank()) return null
        val line = when (val h = io.github.cyberdi3go.penguinshell.core.HistoryExpansion.expand(command, history)) {
            is io.github.cyberdi3go.penguinshell.core.HistoryExpansion.Result.Expanded -> h.line
            else -> command
        }
        return io.github.cyberdi3go.penguinshell.core.DangerDetector.check(line)
    }
}
