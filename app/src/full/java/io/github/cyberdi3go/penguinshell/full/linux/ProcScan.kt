/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import java.io.File

/**
 * lectura de /proc desde Android (sin arrancar nada en Linux). Los procesos del
 * invitado son procesos reales del UID de la app trazados por proot, así que se ven aquí.
 *
 * - [extraProcesses]: cualquier proceso vivo de nuestro UID que no sea la app ni los conocidos
 * (proot, la bash de usuario y, con root, la cadena sudo → bash). Incluye huérfanos de `nohup`
 * y demonios que acabaron colgando de init. Los zombis no cuentan.
 * - [rootShell]: comprobación previa a poner la marca en la shell de root: el grupo en primer
 * plano del PTY (`tpgid` de /proc/<bash>/stat, lo mismo que tcgetpgrp del master) es una bash
 * hija de sudo hija de NUESTRA bash de usuario (o, con `use_pty`, sudo hijo de nuestra bash con
 * una única bash nieta por la cadena sudo → sudo). Bajo proot `comm` puede ser el del loader,
 * así que el nombre se toma de `argv[0]` (/proc/<pid>/cmdline) además de `comm`.
 */
class ProcScan(private val proc: File = File("/proc")) {
    data class Info(val pid: Int, val ppid: Int, val uid: Int, val state: Char, val name: String, val argv0: String, val tpgid: Int)

    fun info(pid: Int): Info? = runCatching {
        val dir = File(proc, pid.toString())
        val status = File(dir, "status").readLines()
        fun field(k: String) = status.firstOrNull { it.startsWith("$k:") }?.substringAfter(':')?.trim()
        val uid = field("Uid")?.split(Regex("\\s+"))?.firstOrNull()?.toInt() ?: return null
        val ppid = field("PPid")?.toInt() ?: return null
        val state = field("State")?.firstOrNull() ?: '?'
        val name = field("Name") ?: ""
        val argv0 = runCatching { File(dir, "cmdline").readBytes().let { b -> String(b, Charsets.UTF_8).substringBefore('\u0000') } }.getOrDefault("")
        val tpgid = runCatching {
            val st = File(dir, "stat").readText()
 // Tras el último ')': estado ppid pgrp session tty_nr tpgid …
            st.substring(st.lastIndexOf(')') + 2).split(' ')[5].toInt()
        }.getOrDefault(-1)
        Info(pid, ppid, uid, state, name, argv0, tpgid)
    }.getOrNull()

    fun all(): List<Info> = (proc.list() ?: emptyArray()).mapNotNull { it.toIntOrNull() }.mapNotNull { info(it) }

 /** Vivos de [uid] que no están en [known] ni son zombis/muertos. */
    fun extraProcesses(uid: Int, known: Set<Int>): Int =
        all().count { it.uid == uid && it.pid !in known && it.state != 'Z' && it.state != 'X' }

 /**
 * la pestaña de proot [prootPid] está ociosa: su bash existe, y NO hay ningún otro
 * proceso vivo bajo proot (hijos, trabajos parados con Ctrl+Z, `sleep`, `ssh`, `tmux` cliente…).
 * Si no se sabe (sin bash todavía, /proc ilegible) → false: no se para.
 */
    fun tabIdle(prootPid: Int): Boolean {
        if (prootPid <= 1) return false
        val list = all()
        val bash = list.filter { it.ppid == prootPid && isBash(it) }.minByOrNull { it.pid } ?: return false
        if (bash.state == 'Z' || bash.state == 'X') return false
        val under = HashSet<Int>().apply { add(prootPid) }
        var grew = true
        while (grew) {
            grew = false
            for (p in list) if (p.pid !in under && p.ppid in under) { under.add(p.pid); grew = true }
        }
        return list.none { it.pid in under && it.pid != prootPid && it.pid != bash.pid && it.state != 'Z' && it.state != 'X' }
    }

 /** La bash de usuario: hija directa de proot ([prootPid]) cuyo nombre es bash. */
    fun userBash(prootPid: Int): Int? =
        all().filter { it.ppid == prootPid && isBash(it) }.minByOrNull { it.pid }?.pid

 /** pids de la cadena de root (sudo… y la bash de root) si se cumple la comprobación; si no, null. */
    fun rootShell(userBash: Int): List<Int>? {
        val me = info(userBash) ?: return null
        val fg = info(me.tpgid) ?: return null
        if (isBash(fg)) {
            val sudo = info(fg.ppid) ?: return null
            if (isSudo(sudo) && sudo.ppid == userBash) return listOf(sudo.pid, fg.pid)
 // use_pty: bash → sudo (monitor) → sudo → nuestra bash; el fg de nuestro PTY sería sudo.
            val outer = info(sudo.ppid) ?: return null
            if (isSudo(sudo) && isSudo(outer) && outer.ppid == userBash) return listOf(outer.pid, sudo.pid, fg.pid)
            return null
        }
        if (isSudo(fg) && fg.ppid == userBash) {
            val list = all()
            val monitors = list.filter { it.ppid == fg.pid && isSudo(it) }
            val shells = list.filter { s -> isBash(s) && (s.ppid == fg.pid || monitors.any { it.pid == s.ppid }) }
            if (shells.size != 1) return null
            val sh = shells[0]
            return listOfNotNull(fg.pid, monitors.firstOrNull { it.pid == sh.ppid }?.pid, sh.pid)
        }
        return null
    }

    companion object {
        private fun base(s: String) = s.substringAfterLast('/').removePrefix("-")
        fun isBash(i: Info) = i.name == "bash" || base(i.argv0) == "bash"
        fun isSudo(i: Info) = i.name == "sudo" || base(i.argv0) == "sudo"
    }
}
