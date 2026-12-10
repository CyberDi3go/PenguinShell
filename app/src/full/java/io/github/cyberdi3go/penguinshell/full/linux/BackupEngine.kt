package io.github.cyberdi3go.penguinshell.full.linux

import io.github.cyberdi3go.penguinshell.core.BackupRules
import io.github.cyberdi3go.penguinshell.core.BackupRules.Violation
import java.io.File
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Lee y pone el modo (07777) de un fichero o carpeta, sin seguir symlinks al leer. */
interface FileModes {
    fun get(p: Path): Int
    fun set(p: Path, mode: Int)
}

/** JVM: `unix:mode` si existe (bits setuid/setgid incluidos); si no, solo rwx con POSIX. */
object NioFileModes : FileModes {
    override fun get(p: Path): Int = try {
        (Files.getAttribute(p, "unix:mode", LinkOption.NOFOLLOW_LINKS) as Int) and 0xFFF
    } catch (_: Exception) {
        var m = 0
        val all = java.nio.file.attribute.PosixFilePermission.values()
        val set = Files.getPosixFilePermissions(p, LinkOption.NOFOLLOW_LINKS)
        for (i in 0 until 9) if (all[i] in set) m = m or (1 shl (8 - i))
        m
    }

    override fun set(p: Path, mode: Int) {
        try {
            Files.setAttribute(p, "unix:mode", mode and 0xFFF)
        } catch (_: UnsupportedOperationException) {
            Files.setPosixFilePermissions(p, TarExtractor.toPerms(mode))
        } catch (_: IllegalArgumentException) {
            Files.setPosixFilePermissions(p, TarExtractor.toPerms(mode))
        }
    }
}

/**
 * F4: copia de seguridad única de Linux (un .tar.gz) de la distro activa. Formato en [BackupRules].
 *
 * Exportar: no sigue symlinks (se guardan como symlink), salta sockets, dispositivos y FIFOs, y
 * nunca incluye shadow/gshadow. Se puede exportar con la sesión abierta: lo que esté escribiendo
 * en ese momento puede quedar a medias (cada fichero se copia con el tamaño que tenía al listarlo).
 *
 * Importar: todo se valida y se extrae en `linuxDir/.import-*` ([SafeTarExtractor]); solo si todo
 * vale se cambia de golpe con rename en `distros/<id>/rootfs` (el viejo a `.rootfs-old-*`, el nuevo
 * a su sitio, y se borra el viejo). Ante cualquier error se borra el temporal y el rootfs actual
 * queda intacto. La distro importada pasa a ser la activa.
 */
class BackupEngine(
    val linuxDir: File,
    private val limits: BackupRules.Limits = BackupRules.Limits(),
    private val modes: FileModes = NioFileModes,
    private val supportedDistros: Set<String> = DEFAULT_SUPPORTED,
) {
    val store = DistroStore(linuxDir)

    data class ExportStats(val files: Int, val dirs: Int, val symlinks: Int, val skipped: Int)

    /** [setupUser] = usuario de la copia que usará el alta (null = el del launcher). */
    class Imported(val settings: ByteArray, val manifest: BackupRules.Manifest, val setupUser: String?)

    // =================================================================== exportar

    fun export(out: OutputStream, launcherSettings: ByteArray, distro: String = store.active): ExportStats {
        if (launcherSettings.size > limits.settingsBytes) throw Violation("launcher settings too large")
        if (distro !in BackupRules.ALLOWED_DISTROS) throw Violation("unsupported distro '$distro'")
        val root = store.rootfs(distro).toPath()
        if (!store.isInstalled(distro)) throw Violation("Linux is not installed")
        var files = 0; var dirs = 0; var links = 0; var skipped = 0
        val gz = GZIPOutputStream(NonClosing(out), 64 * 1024)
        val w = TarWriter(gz, limits)
        val now = System.currentTimeMillis() / 1000
        val user = LinuxUser.read(store.dir(distro))
        val manifest = BackupRules.Manifest(BackupRules.FORMAT, distro, user)
        w.bytes(BackupRules.MANIFEST, BackupRules.formatManifest(manifest).toByteArray(), 384, now)
        w.dir(BackupRules.LAUNCHER_DIR + "/", 448, now)
        w.bytes(BackupRules.SETTINGS, launcherSettings, 384, now)
        w.dir(BackupRules.ROOTFS + "/", modes.get(root), mtime(root))

        val stack = ArrayDeque<Pair<Path, String>>()
        stack.addLast(root to "")
        while (stack.isNotEmpty()) {
            val (dir, rel) = stack.removeLast()
            val children = Files.newDirectoryStream(dir).use { s -> s.map { it }.sortedBy { it.fileName.toString() } }
            for (child in children) {
                val childRel = if (rel.isEmpty()) child.fileName.toString() else rel + "/" + child.fileName
                if (BackupRules.excludedFromExport(childRel)) continue
                val a = Files.readAttributes(child, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
                val name = BackupRules.ROOTFS + "/" + childRel
                val mt = a.lastModifiedTime().to(java.util.concurrent.TimeUnit.SECONDS)
                when {
                    a.isSymbolicLink -> { w.symlink(name, Files.readSymbolicLink(child).toString(), mt); links++ }
                    a.isDirectory -> { w.dir("$name/", modes.get(child), mt); dirs++; stack.addLast(child to childRel) }
                    a.isRegularFile -> { w.file(name, child, a.size(), modes.get(child), mt); files++ }
                    else -> skipped++ // socket, dispositivo o FIFO
                }
            }
        }
        w.finish()
        gz.finish()
        gz.flush()
        return ExportStats(files, dirs, links, skipped)
    }

    private fun mtime(p: Path) = Files.getLastModifiedTime(p, LinkOption.NOFOLLOW_LINKS).to(java.util.concurrent.TimeUnit.SECONDS)

    // =================================================================== importar

    fun import(input: InputStream): Imported {
        linuxDir.mkdirs()
        recoverLeftovers()
        val tmp = Files.createTempDirectory(linuxDir.toPath(), ".import-")
        try {
            val newRoot = tmp.resolve(BackupRules.ROOTFS)
            Files.createDirectory(newRoot)
            val res = SafeTarExtractor(limits, modes, supportedDistros).extract(input, newRoot, backup = true)
            val manifest = res.manifest!!
            swapIn(newRoot, manifest.distro, res.setupUser)
            return Imported(res.settings!!, manifest, res.setupUser)
        } finally {
            runCatching { FileTree.deleteRecursively(tmp.toFile()) }
        }
    }

    /** Cambio atómico: viejo a un lado, nuevo a su sitio; si falla, se revierte. */
    private fun swapIn(newRoot: Path, distro: String, setupUser: String?) {
        val dir = store.dir(distro)
        Files.createDirectories(dir.toPath())
        LinuxUser.clear(dir) // sin shadow: el primer arranque vuelve a pedir la contraseña
        LinuxUser.clearSetup(dir)
        val cur = store.rootfs(distro).toPath()
        val old = dir.toPath().resolve(OLD_PREFIX + java.util.UUID.randomUUID())
        val hadOld = Files.exists(cur, LinkOption.NOFOLLOW_LINKS)
        if (hadOld) Files.move(cur, old, StandardCopyOption.ATOMIC_MOVE)
        try {
            Files.move(newRoot, cur, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: Exception) {
            if (hadOld) runCatching { Files.move(old, cur, StandardCopyOption.ATOMIC_MOVE) }
            throw e
        }
        if (setupUser != null) LinuxUser.writeSetup(dir, setupUser)
        store.marker(distro).writeText("backup $distro\n")
        store.setActive(distro)
        if (hadOld) runCatching { FileTree.deleteRecursively(old.toFile()) }
    }

    /**
     * Restos de un import cortado (p. ej. la app murió): si a una distro le falta `rootfs` pero hay
     * un `.rootfs-old-*`, se devuelve a su sitio; los demás restos se borran.
     */
    fun recoverLeftovers() {
        linuxDir.listFiles()?.forEach { k -> if (k.name.startsWith(".import-")) runCatching { FileTree.deleteRecursively(k) } }
        for (d in store.distrosDir.listFiles() ?: return) {
            val kids = d.listFiles() ?: continue
            val olds = kids.filter { it.name.startsWith(OLD_PREFIX) }
            val rootfs = File(d, "rootfs").toPath()
            if (!Files.exists(rootfs, LinkOption.NOFOLLOW_LINKS) && olds.size == 1) {
                runCatching { Files.move(olds[0].toPath(), rootfs, StandardCopyOption.ATOMIC_MOVE) }
            }
            for (k in olds) if (k.exists()) runCatching { FileTree.deleteRecursively(k) }
        }
    }

    // =================================================================== tar

    private class NonClosing(out: OutputStream) : FilterOutputStream(out) {
        override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
        override fun close() = flush()
    }

    /** Escritor ustar con cabeceras pax para rutas o destinos de más de 100 bytes. */
    class TarWriter(private val out: OutputStream, private val limits: BackupRules.Limits) {
        private var entries = 0
        private var total = 0L

        fun dir(name: String, mode: Int, mtime: Long) = header(name, '5', 0, mode, mtime, "")
        fun symlink(name: String, target: String, mtime: Long) = header(name, '2', 0, 511, mtime, target)

        fun bytes(name: String, data: ByteArray, mode: Int, mtime: Long) {
            header(name, '0', data.size.toLong(), mode, mtime, "")
            out.write(data); pad(data.size.toLong())
        }

        /** Copia exactamente [size] bytes (si el fichero cambió mientras tanto, se recorta o rellena con ceros). */
        fun file(name: String, path: Path, size: Long, mode: Int, mtime: Long) {
            if (size > limits.entryBytes) throw Violation("file too large for a backup: $name")
            header(name, '0', size, mode, mtime, "")
            var left = size
            val buf = ByteArray(64 * 1024)
            Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS).use { input ->
                while (left > 0) {
                    val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                    if (n < 0) break
                    out.write(buf, 0, n); left -= n
                }
            }
            while (left > 0) { val n = minOf(buf.size.toLong(), left).toInt(); java.util.Arrays.fill(buf, 0, n, 0); out.write(buf, 0, n); left -= n }
            pad(size)
        }

        fun finish() { out.write(ByteArray(BLOCK * 2)) }

        private fun header(name: String, type: Char, size: Long, mode: Int, mtime: Long, link: String) {
            val nb = name.toByteArray(Charsets.UTF_8)
            val lb = link.toByteArray(Charsets.UTF_8)
            if (nb.size > limits.pathBytes || lb.size > limits.pathBytes) throw Violation("path too long for a backup: $name")
            if (++entries > limits.entries) throw Violation("too many files for a backup")
            total += size + BLOCK
            if (total > limits.totalBytes) throw Violation("Linux is too large for a backup")
            if (nb.size > 100 || lb.size > 100) {
                val sb = StringBuilder()
                if (nb.size > 100) sb.append(paxRecord("path", name))
                if (lb.size > 100) sb.append(paxRecord("linkpath", link))
                val pax = sb.toString().toByteArray(Charsets.UTF_8)
                out.write(block("././@PaxHeader".toByteArray(), 'x', pax.size.toLong(), 420, mtime, ByteArray(0)))
                out.write(pax); pad(pax.size.toLong())
            }
            out.write(block(nb.copyOf(minOf(nb.size, 100)), type, size, mode, mtime, lb.copyOf(minOf(lb.size, 100))))
        }

        private fun pad(size: Long) {
            val p = ((BLOCK - size % BLOCK) % BLOCK).toInt()
            if (p > 0) out.write(ByteArray(p))
        }

        companion object {
            fun paxRecord(key: String, value: String): String {
                val body = " $key=$value\n"
                val bl = body.toByteArray(Charsets.UTF_8).size
                var len = bl + 1
                while (len.toString().length + bl != len) len = len.toString().length + bl
                return "$len$body"
            }

            fun block(name: ByteArray, type: Char, size: Long, mode: Int, mtime: Long, link: ByteArray): ByteArray {
                val h = ByteArray(BLOCK)
                System.arraycopy(name, 0, h, 0, name.size)
                octal(h, 100, 8, (mode and 0xFFF).toLong())
                octal(h, 108, 8, 0); octal(h, 116, 8, 0) // uid/gid 0: el rootfs es «de root» dentro de proot
                octal(h, 124, 12, size)
                octal(h, 136, 12, maxOf(0L, minOf(mtime, 0x1FFFFFFFFL)))
                for (i in 148 until 156) h[i] = ' '.code.toByte()
                h[156] = type.code.toByte()
                System.arraycopy(link, 0, h, 157, link.size)
                "ustar".toByteArray().copyInto(h, 257); h[262] = 0
                h[263] = '0'.code.toByte(); h[264] = '0'.code.toByte()
                "root".toByteArray().copyInto(h, 265); "root".toByteArray().copyInto(h, 297)
                var sum = 0
                for (b in h) sum += b.toInt() and 0xFF
                octal(h, 148, 7, sum.toLong()); h[155] = ' '.code.toByte()
                return h
            }

            private fun octal(h: ByteArray, off: Int, len: Int, v: Long) {
                val s = java.lang.Long.toOctalString(v).padStart(len - 1, '0')
                require(s.length <= len - 1) { "tar field overflow" }
                s.toByteArray().copyInto(h, off); h[off + len - 1] = 0
            }
        }
    }

    /** Lector de tar en streaming (ustar, pax y nombres largos GNU) con límites. */
    class TarReader(private val input: InputStream, private val limits: BackupRules.Limits) {
        class Entry(val name: String, val type: Char, val size: Long, val mode: Long, val uid: Long, val mtime: Long, val link: String) {
            val isRegular get() = type == '0' || type == '\u0000' || type == '7'
        }

        private var left = 0L   // bytes de datos pendientes de la entrada actual
        private var padLeft = 0L
        private var entries = 0
        private var ended = false

        fun next(): Entry? {
            skipRest()
            var longName: String? = null; var longLink: String? = null
            var pax: Map<String, String> = emptyMap()
            val h = ByteArray(BLOCK)
            while (true) {
                if (!TarExtractor.readFully(input, h)) throw Violation("truncated backup")
                if (h.all { it == 0.toByte() }) { ended = true; return null }
                if (!TarExtractor.checksumOk(h)) throw Violation("corrupt backup (bad header)")
                if (++entries > limits.entries) throw Violation("too many entries in backup")
                val type = h[156].toInt().toChar()
                val rawSize = TarExtractor.parseOctal(h, 124, 12)
                when (type) {
                    'x', 'L', 'K' -> {
                        if (rawSize < 0 || rawSize > limits.metaBytes) throw Violation("corrupt backup (header too large)")
                        val b = ByteArray(rawSize.toInt())
                        if (!TarExtractor.readFully(input, b) && b.isNotEmpty()) throw Violation("truncated backup")
                        discard(TarExtractor.padded(rawSize) - rawSize)
                        val text = String(b, Charsets.UTF_8)
                        when (type) {
                            'x' -> pax = TarExtractor.parsePax(text)
                            'L' -> longName = text.trimEnd('\u0000')
                            else -> longLink = text.trimEnd('\u0000')
                        }
                        continue
                    }
                    'g' -> {
                        if (rawSize < 0 || rawSize > limits.metaBytes) throw Violation("corrupt backup (header too large)")
                        discard(TarExtractor.padded(rawSize)); continue
                    }
                }
                val size = pax["size"]?.let { it.toLongOrNull() ?: throw Violation("corrupt backup (bad size)") } ?: rawSize
                if (size < 0 || size > limits.entryBytes) throw Violation("file too large in backup")
                val name = pax["path"] ?: longName ?: ustarName(h)
                val link = pax["linkpath"] ?: longLink ?: TarExtractor.cString(h, 157, 100)
                val uid = pax["uid"]?.let { it.toLongOrNull() ?: -1L } ?: TarExtractor.parseOctal(h, 108, 8)
                val mtime = pax["mtime"]?.substringBefore('.')?.toLongOrNull() ?: TarExtractor.parseOctal(h, 136, 12)
                left = size
                padLeft = TarExtractor.padded(size) - size
                return Entry(name, type, size, TarExtractor.parseOctal(h, 100, 8), uid, mtime, link)
            }
        }

        fun readBytes(size: Long): ByteArray {
            require(size == left && size <= Int.MAX_VALUE)
            val b = ByteArray(size.toInt())
            if (b.isNotEmpty() && !TarExtractor.readFully(input, b)) throw Violation("truncated backup")
            left = 0
            return b
        }

        fun copyTo(out: OutputStream, size: Long) {
            require(size == left)
            val buf = ByteArray(64 * 1024)
            while (left > 0) {
                val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                if (n < 0) throw Violation("truncated backup")
                out.write(buf, 0, n); left -= n
            }
        }

        fun skipRest() { discard(left + padLeft); left = 0; padLeft = 0 }

        /** Tras el bloque final: lee lo que quede (relleno) para que GZIP compruebe su CRC. */
        fun drain() {
            if (!ended) throw Violation("truncated backup")
            val buf = ByteArray(64 * 1024)
            while (input.read(buf) >= 0) { /* cuenta para los límites */ }
        }

        private fun discard(n: Long) {
            var r = n
            val buf = ByteArray(64 * 1024)
            while (r > 0) {
                val k = input.read(buf, 0, minOf(buf.size.toLong(), r).toInt())
                if (k < 0) throw Violation("truncated backup")
                r -= k
            }
        }

        private fun ustarName(h: ByteArray): String {
            val name = TarExtractor.cString(h, 0, 100)
            if (TarExtractor.cString(h, 257, 5) == "ustar") {
                val prefix = TarExtractor.cString(h, 345, 155)
                if (prefix.isNotEmpty()) return "$prefix/$name"
            }
            return name
        }
    }

    companion object {
        const val DEFAULT_DISTRO = RootfsSpec.DEFAULT_ID
        /** Solo se importan distros permitidas que esta versión sabe montar. */
        val DEFAULT_SUPPORTED: Set<String> = RootfsSpec.ALL.map { it.id }.toSet() intersect BackupRules.ALLOWED_DISTROS
        private const val BLOCK = 512
        private const val OLD_PREFIX = ".rootfs-old-"
    }
}
