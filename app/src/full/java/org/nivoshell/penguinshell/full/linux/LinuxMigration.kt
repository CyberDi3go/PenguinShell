/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.core.HostnameRule
import org.nivoshell.penguinshell.full.linux.L2sRepair.Kind
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.attribute.BasicFileAttributes

/**
 * lo que se hace en el host justo antes de arrancar proot.
 *
 * 1. Siempre: [L2sRepair] (antes de CUALQUIER apt/dpkg; Linux está parado, sin carrera con dpkg).
 * 2. Una vez por rootfs y versión ([VERSION], guardada en las prefs junto a la identidad del
 * rootfs, así una reinstalación vuelve a migrar): `/etc/sudoers.d/90-tl-user` (0440),
 * `/usr/local/bin/su` (755), frontend Teletype de debconf escrito en su base
 * (`/var/cache/debconf/config.dat`), `/etc/hostname` y `/etc/hosts`.
 *
 * Todo son ficheros del host: sin red, sin proot y sin preguntar nada. Idempotente.
 *
 * Antes de escribir nada se comprueba, con lstat y sin seguir enlaces, que cada componente de
 * `etc`, `etc/sudoers.d`, `usr`, `usr/local`, `usr/local/bin` y (si existe) `var/cache/debconf`
 * es un directorio real, y que los destinos `90-tl-user`, `su`, `hostname`, `hosts` y
 * `config.dat` no son enlaces. Si algo no cuadra no se escribe NADA, no se marca como migrada y
 * se avisa en el terminal ([SKIP_MESSAGE], sin código 3: no hace falta reinstalar). El detalle
 * queda en el log. La escritura es temporal + fsync + rename en el mismo directorio real
 * ([Bootstrap.writeAtomic]).
 */
object LinuxMigration {
    const val VERSION = 3

    data class Outcome(val repair: L2sRepair.Result, val migrated: Boolean, val warning: String? = null, val detail: String? = null)

    fun beforeStart(rootfs: File, prefs: LinuxPrefs, user: String?, host: String, family: RootfsSpec.Family): Outcome {
        val repair = runCatching { L2sRepair.repair(rootfs) }.getOrDefault(L2sRepair.Result.NOTHING)
        val stamp = "$VERSION:" + (rootfsKey(rootfs) ?: "?")
        if (prefs.migration == stamp && !stamp.endsWith(":?")) return Outcome(repair, false)

        val problems = check(rootfs, family)
        if (problems.isNotEmpty()) {
            val detail = problems.joinToString("; ")
            return Outcome(repair, false, warning = "$SKIP_MESSAGE ($detail)", detail = detail)
        }

        if (user != null && LinuxUser.isValid(user)) {
            val sudoers = L2sRepair.ensureDir(rootfs, "etc/sudoers.d") ?: return blocked(repair, "etc/sudoers.d")
            Bootstrap.writeAtomic(sudoers.resolve(ShellScripts.SUDOERS_NAME).toFile(), ShellScripts.sudoers(user), "r--r-----")
        }
        val bin = L2sRepair.ensureDir(rootfs, "usr/local/bin") ?: return blocked(repair, "usr/local/bin")
        writeSuInto(bin.toFile())
        MobilePackages.install(bin.toFile())
        if (family == RootfsSpec.Family.APT && L2sRepair.kind(rootfs, "var/cache/debconf/config.dat") == Kind.REAL_FILE) {
            runCatching { setDebconfTeletype(rootfs) }
        }
        Bootstrap.writeHostname(rootfs, HostnameRule.orDefault(host))
        if (user != null) prefs.migration = stamp
        return Outcome(repair, true)
    }

    private fun blocked(repair: L2sRepair.Result, path: String) =
        Outcome(repair, false, warning = "$SKIP_MESSAGE ($path)", detail = path)

 /**
 * Comprueba caminos y destinos sin escribir ni crear nada. Las carpetas que se pueden crear
 * (`etc/sudoers.d`, `usr/local`, `usr/local/bin`) pueden faltar; un enlace o un no-directorio
 * en cualquier tramo, o un destino que sea un enlace, bloquea toda la migración.
 */
    fun check(rootfs: File, family: RootfsSpec.Family): List<String> {
        val out = ArrayList<String>()
        fun dir(rel: String, mustExist: Boolean) {
            when (val k = L2sRepair.kind(rootfs, rel)) {
                Kind.REAL_DIR -> Unit
                Kind.MISSING -> if (mustExist) out += "$rel is missing"
                Kind.SYMLINK -> out += "$rel is a symbolic link"
                else -> out += "$rel is not a real directory ($k)"
            }
        }
        fun notLink(rel: String) {
            if (L2sRepair.kind(rootfs, rel) == Kind.SYMLINK) out += "$rel is a symbolic link"
        }
        dir("etc", mustExist = true)
        notLink("etc/hostname"); notLink("etc/hosts"); notLink("etc/bash.bashrc")
        dir("etc/sudoers.d", mustExist = false)
        notLink("etc/sudoers.d/${ShellScripts.SUDOERS_NAME}")
        dir("usr", mustExist = true)
        dir("usr/local", mustExist = false)
        dir("usr/local/bin", mustExist = false)
        notLink("usr/local/bin/su")
        if (family == RootfsSpec.Family.APT) {
            when (L2sRepair.kind(rootfs, "var/cache/debconf")) {
                Kind.MISSING -> Unit // sin debconf aún: se omite el frontend, el resto sigue
                Kind.REAL_DIR -> notLink("var/cache/debconf/config.dat")
                Kind.SYMLINK -> out += "var/cache/debconf is a symbolic link"
                else -> {
 // Un tramo intermedio (var, var/cache) no es un directorio real.
                    for (p in listOf("var", "var/cache", "var/cache/debconf")) {
                        val k = L2sRepair.kind(rootfs, p)
                        if (k != Kind.REAL_DIR) { out += "$p is not a real directory ($k)"; break }
                    }
                }
            }
        }
        return out
    }

 /** Identidad del rootfs (dispositivo+inodo): cambia al reinstalar. */
    fun rootfsKey(rootfs: File): String? = runCatching {
        Files.readAttributes(rootfs.toPath(), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS).fileKey()?.toString()
    }.getOrNull()

    const val SU_MARK = "# PenguinShell: su -> sudo -i"
    const val SU_MARK_LEGACY = "# Terminal Launcher: su -> sudo -i"
    val SU_SCRIPT = "#!/bin/sh\n$SU_MARK\n" +
        "case \"\$#:\${1-}\" in 0:|1:-|1:-l|1:--login) exec sudo -i ;; *) exec /usr/bin/su \"\$@\" ;; esac\n"

 /** `/usr/local/bin/su` (755). Si ya hay uno que no es nuestro, no se toca. [dir] es la carpeta real. */
    private fun writeSuInto(dir: File) {
        val f = File(dir, "su")
        val p = f.toPath()
        if (Files.isSymbolicLink(p)) return
        if (Files.exists(p, LinkOption.NOFOLLOW_LINKS)) {
            val cur = runCatching { f.readText() }.getOrNull() ?: return
            if (cur == SU_SCRIPT) return
            if (!cur.contains(SU_MARK) && !cur.contains(SU_MARK_LEGACY)) return
        }
        Bootstrap.writeAtomic(f, SU_SCRIPT, "rwxr-xr-x")
    }

 /** Igual que [writeSu] sobre `usr/local/bin` de [rootfs] (tests y arranques ya comprobados). */
    fun writeSu(rootfs: File) {
        val dir = L2sRepair.ensureDir(rootfs, "usr/local/bin") ?: return
        writeSuInto(dir.toFile())
    }

 /**
 * Lo mismo que `echo "debconf debconf/frontend select Teletype" | debconf-set-selections`,
 * escrito en la base de debconf: Value Teletype y Flags seen en la entrada debconf/frontend.
 */
    fun setDebconfTeletype(rootfs: File): Boolean {
        if (L2sRepair.kind(rootfs, "var/cache/debconf") != Kind.REAL_DIR) return false
        if (L2sRepair.kind(rootfs, "var/cache/debconf/config.dat") != Kind.REAL_FILE) return false
        val f = L2sRepair.resolve(rootfs, "var/cache/debconf/config.dat").toFile()
        val old = f.readText(Charsets.UTF_8)
        val new = withTeletype(old)
        if (new != old) Bootstrap.writeAtomic(f, new, "rw-r--r--")
        return true
    }

    fun withTeletype(text: String): String {
        val stanzas = text.split(Regex("\n\n+")).map { it.trim('\n') }.filter { it.isNotEmpty() }.toMutableList()
        val i = stanzas.indexOfFirst { s -> s.lines().any { it == "Name: debconf/frontend" } }
        val fixed = { s: String ->
            val lines = s.lines().filterNot { it.startsWith("Value:") }.toMutableList()
            val at = lines.indexOfFirst { it.startsWith("Template:") }.let { if (it < 0) 0 else it } + 1
            lines.add(at.coerceAtMost(lines.size), "Value: Teletype")
            val flags = lines.indexOfFirst { it.startsWith("Flags:") }
            if (flags < 0) lines.add("Flags: seen")
            else if (!lines[flags].substringAfter(':').trim().split(Regex("[ ,]+")).contains("seen"))
                lines[flags] = lines[flags].trimEnd() + ", seen"
            lines.joinToString("\n")
        }
        if (i >= 0) stanzas[i] = fixed(stanzas[i])
        else stanzas += "Name: debconf/frontend\nTemplate: debconf/frontend\nValue: Teletype\nOwners: debconf\nFlags: seen"
        return stanzas.joinToString("\n\n") + "\n\n"
    }

 /** Aviso en el terminal si la migración no se aplicó (sin código 3: no hace falta reinstalar). */
    const val SKIP_MESSAGE =
        "linux: some system paths are symbolic links, so the file update was not applied. Nothing was changed."
}
