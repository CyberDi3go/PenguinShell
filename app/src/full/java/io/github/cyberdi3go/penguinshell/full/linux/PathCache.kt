/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions

/**
 * caché del PATH del invitado generada desde Kotlin, sin arrancar proot.
 *
 * Solo `lstat` (NOFOLLOW_LINKS) y nunca se sigue un enlace: una carpeta del PATH que sea un
 * enlace (p. ej. `/bin -> usr/bin` en merged-usr) se salta (su destino ya está en el PATH), y un
 * enlace dentro de un `bin` cuenta como nombre sin resolverse (un enlace absoluto como
 * `/etc/alternatives/…` apuntaría a rutas de Android). Se guarda en [store] (almacenamiento
 * privado) con la firma de las carpetas (mtime) y se rehace si cambia o tras [invalidate]
 * (apt, dpkg, `linux install`).
 */
class PathCache(private val rootfs: File, private val store: File) {
    @Volatile private var mem: Pair<String, Set<String>>? = null

    private fun dirs(): List<File> = ProotCommand.GUEST_PATH.split(':').map { File(rootfs, it.removePrefix("/")) }

 /** Firma: mtime (lstat) de cada carpeta real del PATH y de las carpetas intermedias. */
    fun signature(): String = dirs().joinToString(",") { d ->
        val p = d.toPath()
        if (!Files.exists(p, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(p) || !Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) "-"
        else runCatching { Files.getLastModifiedTime(p, LinkOption.NOFOLLOW_LINKS).toMillis().toString() }.getOrDefault("?")
    }

    fun names(): Set<String> {
        val sig = signature()
        mem?.let { (s, n) -> if (s == sig) return n }
        readStore()?.let { (s, n) -> if (s == sig) { mem = sig to n; return n } }
        val n = scan()
        mem = sig to n
        runCatching { writeStore(sig, n) }
        return n
    }

    fun contains(name: String): Boolean = name.isNotEmpty() && '/' !in name && name in names()

    fun invalidate() {
        mem = null
        runCatching { Files.deleteIfExists(store.toPath()) }
    }

 /** Recorre los `bin` sin seguir enlaces. Nombres con controles o `/` fuera. */
    fun scan(): Set<String> {
        val out = java.util.TreeSet<String>()
 // Algún tramo intermedio enlace (p. ej. rootfs/usr -> …): se salta entero.
        for (d in dirs()) {
            if (!realDir(d)) continue
            runCatching {
                Files.newDirectoryStream(d.toPath()).use { ds ->
                    for (p in ds) {
                        if (out.size >= MAX_NAMES) break
                        val n = p.fileName.toString()
                        if (n.isEmpty() || n.length > 255 || n.any { it < ' ' || it == '\u007f' }) continue
                        val link = Files.isSymbolicLink(p)
                        val ok = link || (Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS) && isExec(p))
                        if (ok) out += n
                    }
                }
            }
        }
        return out
    }

    private fun isExec(p: java.nio.file.Path): Boolean = runCatching {
        Files.getPosixFilePermissions(p, LinkOption.NOFOLLOW_LINKS).any { it.name.endsWith("_EXECUTE") }
    }.getOrDefault(true)

    private fun realDir(d: File): Boolean {
        var cur: File? = d
        val root = rootfs.absoluteFile
        while (cur != null && cur.absoluteFile != root) {
            val p = cur.toPath()
            if (Files.isSymbolicLink(p) || !Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) return false
            cur = cur.parentFile
        }
        return true
    }

    private fun readStore(): Pair<String, Set<String>>? = runCatching {
        if (!store.isFile) return null
        val lines = store.readLines()
        if (lines.isEmpty() || !lines[0].startsWith("sig=")) return null
        lines[0].removePrefix("sig=") to lines.drop(1).filter { it.isNotEmpty() }.toSet()
    }.getOrNull()

    private fun writeStore(sig: String, names: Set<String>) {
        store.parentFile?.mkdirs()
        val tmp = File(store.parentFile, store.name + ".tmp")
        FileOutputStream(tmp).use { o ->
            o.write(("sig=$sig\n" + names.joinToString("\n") + "\n").toByteArray(Charsets.UTF_8)); o.fd.sync()
        }
        runCatching { Files.setPosixFilePermissions(tmp.toPath(), PosixFilePermissions.fromString("rw-------")) }
        Files.move(tmp.toPath(), store.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    companion object {
        const val MAX_NAMES = 20_000

 /** ¿La orden ([first] palabra o tras sudo) cambia los paquetes? Entonces se rehace la caché. */
        fun changesPackages(command: String): Boolean {
            val w = command.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            val i = if (w.firstOrNull() == "sudo") 1 else 0
            return w.getOrNull(i) in setOf("apt", "apt-get", "dpkg", "dnf", "rpm", "aptitude", "pip", "pip3") ||
                (w.firstOrNull() == "sudo" && w.size == 2 && w[1] == "-i")
        }
    }
}
