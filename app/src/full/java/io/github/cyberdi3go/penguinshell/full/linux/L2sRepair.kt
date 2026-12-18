/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * port a Kotlin de `native/tests/l2s-repair.sh` (mismo orden y mismo resultado
 * cuando los caminos son directorios reales).
 *
 * Repara un rootfs dañado por el bug de link2symlink de proot v5.5.0: un unlink/rename de
 * un enlace falso borraba el fichero original, y quedaban `/var/lib/dpkg/status` y `status-old`
 * como enlaces colgantes, y `/etc/<base>.lock` y `/etc/<base>.<pid>` como enlaces huérfanos.
 *
 * - Corre en el HOST, sin proot y sin red, ANTES DE CADA arranque de proot ([FullLinux]): Linux
 * está parado, así que no hay carrera con dpkg, y queda hecha antes de cualquier apt o dpkg (el
 * de la oferta o el que teclee el usuario). Es rápida e idempotente; con el proot 
 * el daño no se repite, así que basta con eso.
 * - Antes de tocar nada se comprueba, en este orden, que `var`, `var/lib`, `var/lib/dpkg` y `etc`
 * son directorios reales ([Files.isDirectory] con [LinkOption.NOFOLLOW_LINKS] y no
 * [Files.isSymbolicLink], lstat). Si un componente falla no se hace lstat del siguiente (el
 * núcleo seguiría un enlace). Si alguno no es un directorio real se sale con
 * [Result.NO_DPKG_DB] (código 3) sin tocar nada; `/etc` no se recorre.
 * - Solo toca nombres concretos. Borra únicamente enlaces simbólicos (colgantes u huérfanos).
 * `goodDb` y la copia no siguen enlaces ni usan `toRealPath`: `status`, `status-new` y
 * `status-old` solo valen como fichero regular. Un enlace no se usa nunca, aunque apunte
 * dentro. Mover/copiar solo de un regular a un nombre ausente (un enlace colgante también
 * cuenta como existente). Si `status` es un enlace vivo: [Result.NO_DPKG_DB], sin restaurar.
 * - [Result.NO_DPKG_DB] = código 3 del script: no hay copia válida de la base de dpkg, o el
 * camino no es de fiar. No se borra nada por su cuenta; el aviso sugiere `linux reinstall` y
 * Linux puede arrancar para recuperar ficheros.
 *
 * La app no ejecuta `l2s-repair.sh`; ese script solo se usa en tests para comparar el resultado.
 */
object L2sRepair {
    enum class Result { NOTHING, REPAIRED, NO_DPKG_DB }

    private val ETC_BASES = listOf("passwd", "group", "shadow", "gshadow", "subuid", "subgid")
    private const val MIN_PACKAGES = 30
    private val NOFOLLOW = arrayOf(LinkOption.NOFOLLOW_LINKS)

    fun repair(rootfs: File): Result {
 // Comprobación previa, en este orden, antes de tocar nada. Si un tramo es un enlace
 // no se hace lstat del siguiente (el núcleo lo seguiría).
        val root = rootfs.toPath()
        val varDir = root.resolve("var")
        if (!isRealDir(varDir)) return Result.NO_DPKG_DB
        val lib = varDir.resolve("lib")
        if (!isRealDir(lib)) return Result.NO_DPKG_DB
        val d = lib.resolve("dpkg")
        if (!isRealDir(d)) return Result.NO_DPKG_DB
        val etc = root.resolve("etc")
        if (!isRealDir(etc)) return Result.NO_DPKG_DB
        var fixed = false

 // 1) dpkg.
        for (f in listOf("status", "status-old")) {
            val p = d.resolve(f)
            if (dangling(p)) { Files.deleteIfExists(p); fixed = true }
        }
        val status = d.resolve("status")
 // Falta o es un enlace: solo se restaura si el nombre está ausente del todo (tampoco
 // un enlace colgante). Un enlace vivo → código 3, sin copiar ni mover.
        if (!isRegular(status)) {
            if (absent(status)) {
                val nw = d.resolve("status-new"); val old = d.resolve("status-old")
                when {
                    goodDb(nw) && writeMove(nw, status) -> fixed = true
                    goodDb(old) && writeCopy(old, status) -> fixed = true
                }
            }
            if (!isRegular(status)) return Result.NO_DPKG_DB
        }
        val old = d.resolve("status-old")
        if (isRegular(status) && absent(old)) {
            if (writeCopy(status, old)) fixed = true
        }
        list(d).filter { it.fileName.toString().startsWith(".l2s.status") && dangling(it) }.forEach { Files.deleteIfExists(it) }

 // 2) /etc: <base>.lock y <base>.<dígito>… como enlaces huérfanos.
        val names = list(etc)
        for (base in ETC_BASES) {
            for (p in names) {
                val n = p.fileName.toString()
                val match = n == "$base.lock" || (n.length > base.length + 1 && n.startsWith("$base.") && n[base.length + 1].isDigit())
                if (match && Files.isSymbolicLink(p)) { Files.deleteIfExists(p); fixed = true }
            }
        }
 // Restos .l2s.* sin nadie que los apunte (en bucle hasta que no quede ninguno suelto).
        var changed = true
        while (changed) {
            changed = false
            val all = list(etc)
            val l2s = all.filter { it.fileName.toString().startsWith(".l2s.") }
            val candidates = all.filter { !it.fileName.toString().startsWith(".") } + l2s
            for (l in l2s) {
                if (!Files.exists(l, *NOFOLLOW) && !Files.isSymbolicLink(l)) continue
                val name = l.fileName.toString()
                val ref = candidates.any { o ->
                    o != l && Files.isSymbolicLink(o) && runCatching { Files.readSymbolicLink(o).fileName?.toString() == name }.getOrDefault(false)
                }
                if (!ref) { Files.deleteIfExists(l); changed = true; fixed = true }
            }
        }
        return if (fixed) Result.REPAIRED else Result.NOTHING
    }

 /**
 * Cada componente de [rel] (y el propio [rootfs]) es un directorio real: lstat, sin seguir
 * enlaces. null si falta alguno, si es un fichero o si es un enlace (aunque apunte dentro).
 */
    fun realDir(rootfs: File, rel: String): Path? {
        var cur = rootfs.toPath()
        if (!Files.isDirectory(cur, *NOFOLLOW)) return null
        for (part in rel.split('/').filter { it.isNotEmpty() }) {
            if (part == "." || part == "..") return null
            cur = cur.resolve(part)
            if (Files.isSymbolicLink(cur) || !Files.isDirectory(cur, *NOFOLLOW)) return null
        }
        return cur
    }

 /**
 * Recorre [rel] sin seguir enlaces. [Kind.MISSING] si un tramo no existe y los anteriores
 * son directorios reales (se puede crear). [Kind.SYMLINK] en el primer enlace, aunque el
 * destino sea un directorio.
 */
    fun kind(rootfs: File, rel: String): Kind {
        var cur = rootfs.toPath()
        if (Files.isSymbolicLink(cur) || !Files.isDirectory(cur, *NOFOLLOW)) {
            return if (Files.isSymbolicLink(cur)) Kind.SYMLINK else Kind.OTHER
        }
        val parts = rel.split('/').filter { it.isNotEmpty() }
        for ((i, part) in parts.withIndex()) {
            if (part == "." || part == "..") return Kind.OTHER
            cur = cur.resolve(part)
            val last = i == parts.lastIndex
            if (Files.isSymbolicLink(cur)) return Kind.SYMLINK
            if (!Files.exists(cur, *NOFOLLOW)) return Kind.MISSING
            if (!last && !Files.isDirectory(cur, *NOFOLLOW)) return Kind.OTHER
        }
        return when {
            Files.isDirectory(cur, *NOFOLLOW) -> Kind.REAL_DIR
            Files.isRegularFile(cur, *NOFOLLOW) -> Kind.REAL_FILE
            else -> Kind.OTHER
        }
    }

    enum class Kind { REAL_DIR, REAL_FILE, SYMLINK, MISSING, OTHER }

 /** Une [rel] al [rootfs] sin consultar el sistema de ficheros (no sigue enlaces). */
    fun resolve(rootfs: File, rel: String): Path {
        var cur = rootfs.toPath()
        for (part in rel.split('/').filter { it.isNotEmpty() }) cur = cur.resolve(part)
        return cur
    }

 /** Crea los tramos que faltan, solo si cada componente existente es un directorio real. */
    fun ensureDir(rootfs: File, rel: String): Path? {
        var cur = rootfs.toPath()
        if (!Files.isDirectory(cur, *NOFOLLOW)) return null
        for (part in rel.split('/').filter { it.isNotEmpty() }) {
            if (part == "." || part == "..") return null
            cur = cur.resolve(part)
            if (Files.isSymbolicLink(cur)) return null
            if (!Files.exists(cur, *NOFOLLOW)) {
                runCatching { Files.createDirectory(cur) }.getOrElse { return null }
            }
            if (!Files.isDirectory(cur, *NOFOLLOW)) return null
        }
        return cur
    }

 /** Directorio real: lstat, sin seguir el último componente. */
    fun isRealDir(p: Path): Boolean = Files.isDirectory(p, *NOFOLLOW) && !Files.isSymbolicLink(p)

    fun isRegular(p: Path): Boolean = Files.isRegularFile(p, *NOFOLLOW) && !Files.isSymbolicLink(p)

 /** Ausente del todo: tampoco un enlace colgante ([Files.exists] sigue el destino). */
    fun absent(p: Path): Boolean = !Files.exists(p) && !Files.isSymbolicLink(p)

    private fun dangling(p: Path) = Files.isSymbolicLink(p) && !Files.exists(p)

 /** Fichero regular, sin seguir enlaces: no usa `toRealPath`. */
    private fun goodDb(p: Path): Boolean {
        if (!isRegular(p)) return false
        var dpkg = false; var n = 0
        runCatching {
            Files.newBufferedReader(p, Charsets.ISO_8859_1).useLines { ls ->
                for (l in ls) if (l.startsWith("Package: ")) { n++; if (l == "Package: dpkg") dpkg = true }
            }
        }.onFailure { return false }
        return dpkg && n >= MIN_PACKAGES
    }

    private fun sameRealDir(src: Path, dest: Path): Boolean {
        val a = src.parent ?: return false
        val b = dest.parent ?: return false
        return isRealDir(a) && isRealDir(b) && a == b
    }

 /** Mueve un fichero regular a un nombre ausente en el mismo directorio real (como `mv`). */
    fun writeMove(src: Path, dest: Path): Boolean {
        if (!isRegular(src) || !absent(dest) || !sameRealDir(src, dest)) return false
        return runCatching { Files.move(src, dest, StandardCopyOption.ATOMIC_MOVE); true }.getOrDefault(false)
    }

 /**
 * Copia un fichero regular a un nombre ausente (tampoco un enlace colgante) en el mismo
 * directorio real. Temporal + rename, sin [StandardCopyOption.REPLACE_EXISTING]. No sigue enlaces.
 */
    fun writeCopy(src: Path, dest: Path): Boolean {
        if (!isRegular(src) || !absent(dest) || !sameRealDir(src, dest)) return false
        val parent = dest.parent ?: return false
        val tmp = parent.resolve(".${dest.fileName}.tl-tmp")
        runCatching { if (Files.exists(tmp, *NOFOLLOW) || Files.isSymbolicLink(tmp)) Files.deleteIfExists(tmp) }
        return try {
            Files.copy(src, tmp, StandardCopyOption.COPY_ATTRIBUTES, LinkOption.NOFOLLOW_LINKS)
            Files.move(tmp, dest, StandardCopyOption.ATOMIC_MOVE)
            true
        } catch (_: Exception) {
            runCatching { Files.deleteIfExists(tmp) }
            false
        }
    }

    private fun list(dir: Path): List<Path> = runCatching {
        Files.newDirectoryStream(dir).use { s -> s.sortedBy { it.fileName.toString() } }
    }.getOrDefault(emptyList())

 /** Aviso para el código 3 (base de dpkg sin copia válida). Nunca se borra nada solo. */
    const val NO_DB_MESSAGE =
        "linux: the package database (/var/lib/dpkg/status) was damaged by an older version and has no valid backup.\n" +
            "apt and dpkg will not work. Your files are still there: copy what you need, then type 'linux reinstall'."
}
