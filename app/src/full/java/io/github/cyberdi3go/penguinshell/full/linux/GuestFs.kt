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

/**
 * lectura local del rootfs vista desde el invitado (para la predicción). Solo lee.
 * Los symlinks se siguen como lo haría Debian (los absolutos, desde la raíz del rootfs), así que
 * nunca se sale del rootfs. /dev, /proc y /sys (montados por proot desde Android) no se leen.
 */
class GuestFs(rootfs: File) {
    private val root: Path = rootfs.toPath().toAbsolutePath().normalize()
    @Volatile private var cmdCache: Pair<List<Long>, Set<String>>? = null
    @Volatile private var histCache: Pair<Triple<String, Long, Long>, List<String>>? = null

 /** Ruta del invitado → ruta real dentro del rootfs, o null (no absoluta, fuera, bucle de enlaces). */
    fun resolve(guest: String): Path? {
        if (!guest.startsWith('/') || guest.any { it == '\u0000' }) return null
        val pending = ArrayDeque(guest.split('/').filter { it.isNotEmpty() })
        val parts = ArrayList<String>()
        var hops = 0
        while (pending.isNotEmpty()) {
            val name = pending.removeFirst()
            if (name == ".") continue
            if (name == "..") { if (parts.isNotEmpty()) parts.removeAt(parts.size - 1); continue }
            val p = join(parts).resolve(name)
            if (Files.isSymbolicLink(p)) {
                if (++hops > MAX_HOPS) return null
                val target = runCatching { Files.readSymbolicLink(p).toString() }.getOrNull() ?: return null
                if (target.startsWith('/')) parts.clear()
                target.split('/').filter { it.isNotEmpty() }.asReversed().forEach { pending.addFirst(it) }
            } else {
                parts += name
            }
        }
        if (parts.isNotEmpty() && parts[0] in HOST_BOUND) return null
        return join(parts)
    }

 /** Entradas de un directorio del invitado (las carpetas acaban en '/'), o null. Máx. [MAX_ENTRIES]. */
    fun list(guestDir: String): List<String>? {
        val dir = resolve(guestDir) ?: return null
        if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) return null
        val base = guestDir.trimEnd('/')
        return runCatching {
            Files.newDirectoryStream(dir).use { ds ->
                ds.asSequence().take(MAX_ENTRIES).map { p ->
                    val n = p.fileName.toString()
                    val isDir = if (Files.isSymbolicLink(p)) resolve("$base/$n")?.let { Files.isDirectory(it, LinkOption.NOFOLLOW_LINKS) } == true
                    else Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)
                    if (isDir) "$n/" else n
                }.toList()
            }
        }.getOrNull()
    }

 /** Ejecutables del PATH del invitado. Se cachea mientras no cambien las carpetas (apt install las cambia). */
    fun commands(): Set<String> {
        val dirs = ProotCommand.GUEST_PATH.split(':').mapNotNull { resolve(it) }.distinct()
            .filter { Files.isDirectory(it, LinkOption.NOFOLLOW_LINKS) }
        val sig = dirs.map { runCatching { Files.getLastModifiedTime(it, LinkOption.NOFOLLOW_LINKS).toMillis() }.getOrDefault(0L) }
        cmdCache?.let { (s, set) -> if (s == sig) return set }
        val out = HashSet<String>()
        for (d in dirs) runCatching {
            Files.newDirectoryStream(d).use { ds ->
                for (p in ds.asSequence().take(MAX_ENTRIES)) {
                    val real = if (Files.isSymbolicLink(p)) resolve("/" + root.relativize(p).toString()) else p
                    if (real != null && Files.isRegularFile(real, LinkOption.NOFOLLOW_LINKS) && Files.isExecutable(real)) {
                        out += p.fileName.toString()
                    }
                }
            }
        }
        val set = out.toSet()
        cmdCache = sig to set
        return set
    }

 /** Últimas líneas de /root/.bash_history, de la más antigua a la más reciente (sin marcas de tiempo). */
    fun history(path: String = HISTORY): List<String> {
        val f = resolve(path) ?: return emptyList()
        if (!Files.isRegularFile(f, LinkOption.NOFOLLOW_LINKS)) return emptyList()
        val key = runCatching { Files.size(f) to Files.getLastModifiedTime(f, LinkOption.NOFOLLOW_LINKS).toMillis() }.getOrNull()
            ?: return emptyList()
        val ck = Triple(path, key.first, key.second)
        histCache?.let { (k, v) -> if (k == ck) return v }
        return runCatching {
            val size = key.first
            val bytes = Files.newByteChannel(f).use { ch ->
                val n = minOf(size, MAX_HISTORY_BYTES.toLong()).toInt()
                ch.position(size - n)
                val buf = java.nio.ByteBuffer.allocate(n)
                while (buf.hasRemaining() && ch.read(buf) > 0) Unit
                buf.array().copyOf(buf.position())
            }
            val lines = String(bytes, Charsets.UTF_8).split('\n')
 // Si se cortó por el tamaño, la primera línea puede venir a medias.
            (if (size > MAX_HISTORY_BYTES) lines.drop(1) else lines)
                .filter { it.isNotBlank() && !it.startsWith('#') }
                .takeLast(MAX_HISTORY_LINES)
        }.getOrDefault(emptyList()).also { histCache = ck to it }
    }

    private fun join(parts: List<String>): Path = parts.fold(root) { a, s -> a.resolve(s) }

    companion object {
        const val HISTORY = "/root/.bash_history"
        const val MAX_HOPS = 40
        const val MAX_ENTRIES = 5000
        const val MAX_HISTORY_BYTES = 256 * 1024
        const val MAX_HISTORY_LINES = 1000
        private val HOST_BOUND = setOf("dev", "proc", "sys")
    }
}
