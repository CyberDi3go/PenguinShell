/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * perfiles de paquetes de Debian. Nada se emula: `tl-setup <perfil>` (escrito en
 * /usr/local/bin del rootfs) llama a `apt-get install` de verdad. Solo paquetes de Debian main.
 */
object LinuxProfiles {
    data class Profile(val name: String, val summary: String, val packages: List<String>) {
        fun command(): String = "tl-setup $name"
    }

    val BASIC = Profile(
        "basic", "editores, paginador, manuales, tmux, curl, git",
        listOf("nano", "vim", "less", "man-db", "htop", "tmux", "curl", "wget", "git", "bash-completion", "ca-certificates"),
    )

    val SYSADMIN = Profile(
        "sysadmin", "ssh/scp/sftp/rsync, git, dig, ping, traceroute, nmap, tmux, screen, jq, python3",
        listOf(
            "openssh-client", "rsync", "git", "curl", "wget", "dnsutils", "iputils-ping", "traceroute", "mtr-tiny",
            "nmap", "netcat-openbsd", "whois", "iproute2", "tmux", "screen", "htop", "vim", "nano", "less", "man-db",
            "python3", "jq", "tree", "file", "lsof", "zip", "unzip", "bash-completion", "ca-certificates",
        ),
    )

    val DEV = Profile(
        "dev", "compiladores y herramientas: build-essential, python3 con venv/pip, git, make",
        listOf("build-essential", "git", "python3", "python3-pip", "python3-venv", "make", "pkg-config", "gdb", "curl"),
    )

    val ALL = listOf(BASIC, SYSADMIN, DEV)

    fun byName(name: String): Profile? = ALL.firstOrNull { it.name == name }

    fun names(): String = "Profiles: " + ALL.joinToString(", ") { it.name }

    fun listing(): String = buildString {
        append("Perfiles de paquetes (se instalan con apt dentro de Debian):\n")
        for (p in ALL) append("  ${p.name.padEnd(9)} ${p.summary}\n")
        append("Ejecuta 'tl-setup <perfil>' en Linux, por ejemplo 'tl-setup sysadmin'.")
    }

    private val SAFE = Regex("[a-z0-9][a-z0-9.+-]*")

 /** Script real de /usr/local/bin/tl-setup (POSIX sh). Los nombres se validan: nada se interpola sin control. */
    fun script(): String {
        require(ALL.all { p -> p.packages.all { SAFE.matches(it) } && SAFE.matches(p.name) })
        val cases = ALL.joinToString("\n") { p -> "  ${p.name}) P=\"${p.packages.joinToString(" ")}\" ;;" }
        val list = ALL.joinToString("\n") { p -> "  echo '  ${p.name.padEnd(9)} ${p.summary.replace("'", "")}'" }
        return """#!/bin/sh
# PenguinShell: perfiles de paquetes de Debian (apt de verdad). Se reescribe al arrancar Linux.
case "${'$'}1" in
$cases
  ""|-h|--help|list)
  echo 'usage: tl-setup <profile>'
$list
  exit 0 ;;
 *) echo "tl-setup: unknown profile '${'$'}1' (try: tl-setup list)" >&2; exit 2 ;;
esac
SUDO=""
[ "${'$'}(id -u)" -ne 0 ] && SUDO="sudo"
echo "Installing: ${'$'}P"
${'$'}SUDO apt-get update || { echo "tl-setup: apt-get update failed (network? try 'linux red on')." >&2; exit 3; }
${'$'}SUDO env DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends ${'$'}P || exit 4
echo "Done. SSH key: ssh-keygen -t ed25519   Limits of proot: tl-limits"
"""
    }
}
