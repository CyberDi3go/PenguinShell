/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.fastfetch

/**
 * Datos que pinta `fastfetch`. Los campos null no se muestran.
 * Se rellenan con APIs públicas y sin permisos nuevos (ver [DeviceInfoCollector]).
 */
data class DeviceInfo(
    val user: String,
    val host: String,
    val androidVersion: String,
    val sdkInt: Int,
    val model: String,
    val manufacturer: String,
    val device: String? = null,
    val kernel: String? = null,
    val uptimeMillis: Long? = null,
    val batteryPercent: Int? = null,
    val charging: Boolean = false,
    val ramUsedBytes: Long? = null,
    val ramTotalBytes: Long? = null,
    val storageUsedBytes: Long? = null,
    val storageTotalBytes: Long? = null,
    val resolution: String? = null,
    val launcherVersion: String? = null,
    val themeName: String? = null,
    /** Apps lanzables visibles (consulta MAIN/LAUNCHER, sin QUERY_ALL_PACKAGES). */
    val packages: Int? = null,
    val shell: String? = null,
    val cpu: String? = null,
)
