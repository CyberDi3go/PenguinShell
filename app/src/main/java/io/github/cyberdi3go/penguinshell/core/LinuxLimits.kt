/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/** límites reales de proot, para `linux limits`, `tl-limits` y los avisos de bash. */
object LinuxLimits {
    val LINES = listOf(
        "Debian runs in proot as a normal Android app: no root on the phone, no kernel modules.",
        "No systemd: systemctl, service and journalctl do not work. Start programs directly (e.g. 'tmux', 'python3 -m http.server 8080').",
        "No ports below 1024: servers must listen on 1024 or higher (e.g. 8080, 2222).",
        "sudo gives root inside Debian only (files, apt), not real root of the kernel: no mount, no iptables, no raw sockets.",
        "ping and traceroute may fail if Android forbids ICMP for apps; use 'curl -I' or 'nc -vz host port' instead.",
        "nmap works for TCP connect scans ('nmap -sT'); SYN/OS scans need raw sockets and fail.",
        "Sessions keep running while you use other apps (foreground service); Android may still stop them in deep sleep.",
        "Shared folder: /mnt/shared is the app folder Android/data/<app>/files/shared (USB or Files app); no storage permission.",
    )

    val TEXT: String get() = LINES.joinToString("\n")

    private val SAFE_TEXT = Regex("[\\x20-\\x7E]*")

 /** Script /usr/local/bin/tl-limits (sin interpolar nada del usuario). */
    fun script(): String {
        require(LINES.all { SAFE_TEXT.matches(it) && '\'' !in it.replace("'", "") })
        val body = LINES.joinToString("\n") { "printf '%s\\n' '" + it.replace("'", "'\\''") + "'" }
        return "#!/bin/sh\n# PenguinShell: limits of proot.\n$body\n"
    }
}
