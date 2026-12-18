/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import java.io.File

/**
 * si Android mata la app con Linux en marcha, los procesos del invitado pueden
 * quedar huérfanos (proot muerto → sus trazados cuelgan de init) y la carpeta temporal de proot, a medias.
 * La siguiente sesión arranca limpia: se matan SOLO los huérfanos de NUESTRO uid (padre = init), se vacía la
 * carpeta temporal de proot y se avisa con una línea discreta. Un fichero marca «sesión en marcha»: se borra al
 * terminar bien; si sigue ahí al arrancar, la anterior no terminó bien.
 */
object LinuxRecovery {
    const val NOTICE = "Linux restarted clean after the app was closed."

    fun marker(linuxDir: File) = File(linuxDir, "session.running")

    fun markRunning(linuxDir: File) { runCatching { linuxDir.mkdirs(); marker(linuxDir).writeText("1") } }
    fun markStopped(linuxDir: File) { runCatching { marker(linuxDir).delete() } }
    fun wasUnclean(linuxDir: File): Boolean = marker(linuxDir).exists()

 /** Mata (SIGKILL) los procesos de [uid] cuyo padre es init (1), salvo [selfPid] y zombis. Devuelve cuántos. */
    fun killOrphans(
        uid: Int,
        selfPid: Int,
        scan: ProcScan = ProcScan(),
        kill: (pid: Int, sig: Int) -> Unit = { p, s -> android.system.Os.kill(p, s) },
    ): Int {
        var n = 0
        for (p in scan.all()) {
            if (p.uid != uid || p.pid == selfPid || p.pid <= 1 || p.ppid != 1 || p.state == 'Z' || p.state == 'X') continue
            if (runCatching { kill(p.pid, 9) }.isSuccess) n++
        }
        return n
    }

 /**
 * Vacía (sin borrar la carpeta) la temporal de proot. Nunca sigue enlaces ([FileTree.deleteRecursively]).
 * si [dir] es un enlace o no es un directorio real (NOFOLLOW_LINKS), no se toca.
 * Con [under] (cacheDir), además exige ruta canónica bajo esa carpeta ([ProotCommand.safeTmpDir]).
 */
    fun cleanTmp(dir: File, under: File? = null): Int {
        val p = dir.toPath()
        if (!java.nio.file.Files.isDirectory(p, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return 0
        if (java.nio.file.Files.isSymbolicLink(p)) return 0
        if (under != null && !ProotCommand.safeTmpDir(under, dir)) return 0
        var n = 0
        dir.listFiles()?.forEach { f ->
            if (runCatching { FileTree.deleteRecursively(f); true }.getOrDefault(false)) n++
        }
        return n
    }

 /**
 * Antes de arrancar la sesión: si la anterior no terminó bien, limpia y devuelve el aviso; si no, null.
 * Siempre deja puesta la marca de «en marcha».
 */
    fun beforeStart(
        linuxDir: File,
        tmpDir: File,
        uid: Int,
        selfPid: Int,
        scan: ProcScan = ProcScan(),
        kill: (Int, Int) -> Unit = { p, s -> android.system.Os.kill(p, s) },
    ): String? {
        val unclean = wasUnclean(linuxDir)
        if (unclean) {
            killOrphans(uid, selfPid, scan, kill)
            cleanTmp(tmpDir)
        }
        markRunning(linuxDir)
        return if (unclean) NOTICE else null
    }
}
