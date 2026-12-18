/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.fake

import android.content.Context
import org.nivoshell.penguinshell.ui.fastfetch.DeviceInfo
import org.nivoshell.penguinshell.ui.fastfetch.DeviceInfoCollector

/**
 * Recoge [DeviceInfo] delegando en [DeviceInfoCollector] (APIs públicas, sin permisos nuevos).
 * Se mantiene el nombre para no romper a quien ya lo usaba como referencia.
 */
object FakeDeviceInfo {
    fun collect(context: Context, user: String, host: String, themeName: String?): DeviceInfo =
        DeviceInfoCollector.collect(context, user, host, themeName)
}
