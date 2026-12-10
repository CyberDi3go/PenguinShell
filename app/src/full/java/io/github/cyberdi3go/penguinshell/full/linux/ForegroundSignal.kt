/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

/**
 * señal al grupo de procesos en PRIMER PLANO del pty (nano, vim…), nunca a toda la sesión.
 * El grupo es el `tpgid` de /proc/<proot>/stat (lo mismo que tcgetpgrp del master). Se rechaza si
 * ese grupo es el de la propia shell o el de proot (no hay programa en primer plano), si no es de
 * nuestro UID o si el pid no es plausible. Solo SIGINT, SIGTERM y SIGKILL.
 */
object ForegroundSignal {
    private val ALLOWED = setOf(2, 9, 15)

    fun send(
        prootPid: Int,
        sig: Int,
        scan: ProcScan = ProcScan(),
        kill: (pid: Int, sig: Int) -> Unit = { p, s -> android.system.Os.kill(p, s) },
    ): Boolean {
        if (prootPid <= 1 || sig !in ALLOWED) return false
        val proot = scan.info(prootPid) ?: return false
        val bash = scan.userBash(prootPid)
        var fg = proot.tpgid
        if (fg <= 1 && bash != null) fg = scan.info(bash)?.tpgid ?: -1
        if (fg <= 1) return false
        if (fg == prootPid || fg == bash) return false
        val leader = scan.info(fg) ?: return false
        if (leader.uid != proot.uid || leader.state == 'Z' || leader.state == 'X') return false
        return runCatching { kill(-fg, sig); true }.getOrDefault(false)
    }
}
