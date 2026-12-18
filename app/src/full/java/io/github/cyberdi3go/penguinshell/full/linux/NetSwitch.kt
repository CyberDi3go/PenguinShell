/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

/** `linux red on|off`: proot (parche 3) corta la red si existe `linux/net-off`. Red activada por defecto. */
class NetSwitch(linuxDir: File) {
    val control = File(linuxDir, CONTROL_NAME)
    val enabled: Boolean get() = !control.exists()
    fun set(on: Boolean) {
        if (on) Files.deleteIfExists(control.toPath())
        else if (!control.exists()) {
            control.parentFile?.mkdirs(); control.writeText("off\n")
            runCatching { Files.setPosixFilePermissions(control.toPath(), PosixFilePermissions.fromString("rw-------")) }
        }
    }
    companion object { const val CONTROL_NAME = "net-off" }
}
