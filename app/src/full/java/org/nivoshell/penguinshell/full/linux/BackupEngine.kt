package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.core.BackupRules
import org.nivoshell.penguinshell.core.BackupRules.Violation
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import java.util.zip.GZIPOutputStream

/** Lee y pone el modo (07777) de un fichero o carpeta, sin seguir symlinks al leer. */
interface FileModes {
    fun get(p: Path): Int
    fun set(p: Path, mode: Int)
    fun readLink(path: Path): String = Files.readSymbolicLink(path).toString()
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
 * nunca incluye shadow/gshadow. Guarda el trabajo antes de exportar. No es una instantánea del
 * sistema de archivos. Si se detecta un cambio de fichero durante la lectura se cancela la copia.
 *
 * Importar: todo se valida y se extrae en `linuxDir/.import-*` ([SafeTarExtractor]); solo si todo
 * vale se cambia con rename en `distros/<id>/rootfs`. Hasta ese último rename se conservan
 * el rootfs anterior y sus marcas de alta en la misma carpeta de recuperación.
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
        if (launcherSettings.size > limits.settingsBytes) throw Violation("los ajustes del launcher ocupan demasiado")
        if (distro !in BackupRules.ALLOWED_DISTROS) throw Violation("distribución no compatible: '$distro'")
        val root = store.rootfs(distro).toPath()
        if (!store.isInstalled(distro)) throw Violation("Linux no está instalado")
        checkCopyActive()
        // Some document providers are pipe based. Batch the header and small writes,
        // and only flush once a complete gzip stream has been produced.
        val target = out.buffered(64 * 1024)
        val gz = object : GZIPOutputStream(NonClosing(target), 64 * 1024) {
            // Nivel rápido para la copia completa, que incluye binarios y paquetes de Debian.
            init { def.setLevel(3) }
            // Release the native deflater on every exit. Only a successful walk gets a trailer.
            override fun finish() = Unit
            fun complete() { super.finish(); target.flush() }
        }
        return gz.use {
            val stats = writeArchive(TarWriter(gz, limits), root, distro, launcherSettings)
            checkCopyActive()
            gz.complete()
            stats
        }
    }

    private class PendingDir(val path: Path, val rel: String, val attrs: BasicFileAttributes)

    private fun attributes(path: Path) =
        Files.readAttributes(path, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)

    private fun checkUnchanged(path: Path, before: BasicFileAttributes) {
        val after = attributes(path)
        if (after.isRegularFile != before.isRegularFile || after.isDirectory != before.isDirectory ||
            after.isSymbolicLink != before.isSymbolicLink || after.fileKey() != before.fileKey() ||
            after.size() != before.size() || after.lastModifiedTime() != before.lastModifiedTime()) {
            throw Violation(FILE_CHANGED)
        }
    }

    private fun writeArchive(w: TarWriter, root: Path, distro: String, launcherSettings: ByteArray): ExportStats {
        var files = 0; var dirs = 0; var skipped = 0
        val links = HashMap<String, String>()
        val now = System.currentTimeMillis() / 1000
        val distroDir = store.dir(distro)
        val user = LinuxUser.read(distroDir) ?: LinuxUser.readSetup(distroDir)
        val manifest = BackupRules.Manifest(BackupRules.FORMAT, distro, user)
        val manifestBytes = BackupRules.formatManifest(manifest).toByteArray()
        if (manifestBytes.size > limits.manifestBytes) throw Violation("el índice de la copia es demasiado grande")
        w.bytes(BackupRules.MANIFEST, manifestBytes, 384, now)
        w.dir(BackupRules.LAUNCHER_DIR + "/", 448, now)
        w.bytes(BackupRules.SETTINGS, launcherSettings, 384, now)
        val initial = attributes(root)
        if (!initial.isDirectory) throw Violation(FILE_CHANGED)
        w.dir(BackupRules.ROOTFS + "/", modes.get(root), initial.lastModifiedTime().to(java.util.concurrent.TimeUnit.SECONDS))

        val stack = ArrayDeque<PendingDir>()
        stack.addLast(PendingDir(root, "", initial))
        while (stack.isNotEmpty()) {
            checkCopyActive()
            val pending = stack.removeLast()
            val dir = pending.path
            val rel = pending.rel
            checkUnchanged(dir, pending.attrs)
            val children = Files.newDirectoryStream(dir).use { stream ->
                val paths = ArrayList<Path>()
                for (path in stream) {
                    checkCopyActive()
                    if (paths.size >= limits.entries) throw Violation("demasiados ficheros para una copia")
                    paths.add(path)
                }
                paths.sort()
                paths
            }
            for (child in children) {
                checkCopyActive()
                val part = child.fileName.toString()
                // Nunca convertir dos nombres distintos en la misma ruta al pasar a UTF-8.
                if (child.fileSystem.getPath(part) != child.fileName) throw Violation("nombre de fichero no válido")
                val childRel = if (rel.isEmpty()) part else "$rel/$part"
                if (BackupRules.excludedFromExport(childRel)) continue
                val a = attributes(child)
                val name = BackupRules.ROOTFS + "/" + childRel
                val mt = a.lastModifiedTime().to(java.util.concurrent.TimeUnit.SECONDS)
                when {
                    a.isSymbolicLink -> {
                        val target = modes.readLink(child)
                        checkUnchanged(child, a)
                        w.symlink(name, target, mt)
                        links[childRel] = target
                    }
                    a.isDirectory -> {
                        w.dir("$name/", modes.get(child), mt)
                        dirs++
                        stack.addLast(PendingDir(child, childRel, a))
                    }
                    a.isRegularFile -> {
                        w.file(name, child, a.size(), modes.get(child), mt)
                        checkUnchanged(child, a)
                        files++
                    }
                    else -> skipped++ // socket, dispositivo o FIFO
                }
            }
            checkUnchanged(dir, pending.attrs)
        }
        // El importador rechaza los ciclos. No entregar una copia que no podrá restaurar.
        for ((path, target) in links) {
            checkCopyActive()
            if (BackupRules.symlinkEscapes(path, target, links, limits)) throw Violation("enlace no válido en la copia")
        }
        w.finish()
        return ExportStats(files, dirs, links.size, skipped)
    }

    // =================================================================== importar

    fun import(input: InputStream): Imported {
        checkCopyActive()
        linuxDir.mkdirs()
        recoverLeftovers()
        val current = store.dir(store.active)
        if (!Files.notExists(current.toPath().resolve(PREVIOUS), LinkOption.NOFOLLOW_LINKS) ||
            current.listFiles()?.any { it.name.startsWith(OLD_PREFIX) } == true) {
            throw IOException("Hay una recuperación de Linux sin terminar")
        }
        val tmp = Files.createTempDirectory(linuxDir.toPath(), ".import-")
        try {
            val newRoot = tmp.resolve(BackupRules.ROOTFS)
            Files.createDirectory(newRoot)
            val res = SafeTarExtractor(limits, modes, supportedDistros).extract(input, newRoot, backup = true)
            val manifest = res.manifest!!
            checkCopyActive()
            swapIn(newRoot, manifest.distro, res.setupUser)
            return Imported(res.settings!!, manifest, res.setupUser)
        } finally {
            runCatching { FileTree.deleteRecursively(tmp.toFile()) }
        }
    }

    private fun markers(dir: File) = listOf(
        LinuxUser.file(dir), LinuxUser.setupFile(dir), LinuxUser.packagesFile(dir), File(dir, DistroStore.MARKER)
    )

    /**
     * El último rename publica el nuevo rootfs. Antes de ese instante la carpeta de recuperación
     * contiene los originales, incluidas las marcas que permiten iniciar la sesión anterior.
     * Se prepara todo lo que requiere escribir datos antes de retirar la instalación actual.
     */
    private fun swapIn(newRoot: Path, distro: String, setupUser: String?) {
        val dir = store.dir(distro)
        Files.createDirectories(dir.toPath())
        val staged = newRoot.parent.toFile()
        if (setupUser != null) LinuxUser.writeSetup(staged, setupUser)
        File(staged, DistroStore.MARKER).writeText("backup $distro\n")
        // En esta versión la única distribución admitida es Debian.
        store.setActive(distro)
        val cur = store.rootfs(distro).toPath()
        val previous = dir.toPath().resolve(PREVIOUS)
        checkCopyActive()
        Files.createDirectory(previous) // nunca reutilizar una recuperación pendiente
        try {
            if (!Files.notExists(cur, LinkOption.NOFOLLOW_LINKS)) {
                if (!Files.isDirectory(cur, LinkOption.NOFOLLOW_LINKS)) throw IOException("sistema de ficheros no válido")
                Files.move(cur, previous.resolve(BackupRules.ROOTFS), StandardCopyOption.ATOMIC_MOVE)
            }
            for (file in markers(dir)) {
                val path = file.toPath()
                if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) continue
                if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw IOException("marca de instalación no válida")
                Files.move(path, previous.resolve(file.name), StandardCopyOption.ATOMIC_MOVE)
            }
            // Desde aquí, cualquier marca en dir pertenece a la nueva instalación.
            Files.createFile(previous.resolve(STAGED))
            if (setupUser != null) Files.move(LinuxUser.setupFile(staged).toPath(), LinuxUser.setupFile(dir).toPath(), StandardCopyOption.ATOMIC_MOVE)
            Files.move(staged.toPath().resolve(DistroStore.MARKER), store.marker(distro).toPath(), StandardCopyOption.ATOMIC_MOVE)
            Files.move(newRoot, cur, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: Exception) {
            runCatching { recoverSwap(dir, previous) }.exceptionOrNull()?.let { e.addSuppressed(it) }
            throw e
        }
        runCatching { FileTree.deleteRecursively(previous.toFile()) }
    }

    /** Repetible incluso si la aplicación se cierra durante la propia recuperación. */
    private fun recoverSwap(dir: File, previous: Path) {
        if (!Files.isDirectory(previous, LinkOption.NOFOLLOW_LINKS)) return
        val root = dir.toPath().resolve(BackupRules.ROOTFS)
        val saved = previous.resolve(BackupRules.ROOTFS)
        if (Files.notExists(root, LinkOption.NOFOLLOW_LINKS)) {
            val staged = previous.resolve(STAGED)
            if (Files.isRegularFile(staged, LinkOption.NOFOLLOW_LINKS)) {
                Files.deleteIfExists(LinuxUser.setupFile(dir).toPath())
                Files.deleteIfExists(dir.toPath().resolve(DistroStore.MARKER))
                Files.delete(staged)
            } else if (!Files.notExists(staged, LinkOption.NOFOLLOW_LINKS)) return
            for (file in markers(dir)) {
                val src = previous.resolve(file.name)
                if (Files.notExists(src, LinkOption.NOFOLLOW_LINKS)) continue
                if (!Files.isRegularFile(src, LinkOption.NOFOLLOW_LINKS) ||
                    !Files.notExists(file.toPath(), LinkOption.NOFOLLOW_LINKS)) return
                Files.move(src, file.toPath(), StandardCopyOption.ATOMIC_MOVE)
            }
            if (Files.isDirectory(saved, LinkOption.NOFOLLOW_LINKS)) Files.move(saved, root, StandardCopyOption.ATOMIC_MOVE)
            Files.delete(previous) // solo si está vacía
        } else if (Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS) &&
            Files.isRegularFile(dir.toPath().resolve(DistroStore.MARKER), LinkOption.NOFOLLOW_LINKS)) {
            FileTree.deleteRecursively(previous.toFile())
        } else {
            Files.delete(previous) // si quedan originales y el estado es ambiguo, se conservan
        }
    }

    /**
     * Restos de un import cortado (p. ej. la app murió): si a una distro le falta `rootfs` pero hay
     * un único `.rootfs-old-*`, se devuelve a su sitio. Conserva los originales si falla el cambio
     * o si no se puede determinar qué carpeta debe restaurarse.
     */
    fun recoverLeftovers() {
        linuxDir.listFiles()?.forEach { k -> if (k.name.startsWith(".import-")) runCatching { FileTree.deleteRecursively(k) } }
        for (d in store.distrosDir.listFiles() ?: return) {
            if (!Files.isDirectory(d.toPath(), LinkOption.NOFOLLOW_LINKS)) continue
            val previous = d.toPath().resolve(PREVIOUS)
            runCatching { recoverSwap(d, previous) }
            if (!Files.notExists(previous, LinkOption.NOFOLLOW_LINKS)) continue
            val kids = d.listFiles() ?: continue
            val olds = kids.filter { it.name.startsWith(OLD_PREFIX) }
            val rootfs = File(d, "rootfs").toPath()
            if (!Files.isDirectory(rootfs, LinkOption.NOFOLLOW_LINKS)) {
                if (Files.notExists(rootfs, LinkOption.NOFOLLOW_LINKS) && olds.size == 1 &&
                    Files.isDirectory(olds[0].toPath(), LinkOption.NOFOLLOW_LINKS)) {
                    runCatching { Files.move(olds[0].toPath(), rootfs, StandardCopyOption.ATOMIC_MOVE) }
                }
                continue
            }
            if (olds.size == 1 && Files.isRegularFile(File(d, DistroStore.MARKER).toPath(), LinkOption.NOFOLLOW_LINKS)) {
                runCatching { FileTree.deleteRecursively(olds.single()) }
            }
        }
    }

    // =================================================================== tar

    private class NonClosing(out: OutputStream) : FilterOutputStream(out) {
        override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
        override fun close() = Unit
    }

    /** Escritor ustar con cabeceras pax para rutas o destinos de más de 100 bytes. */
    class TarWriter(private val out: OutputStream, private val limits: BackupRules.Limits) {
        private var entries = 0
        private val endBlocks = ByteArray(BLOCK * 2)
        private var total = endBlocks.size.toLong()
        private val buffer = ByteArray(64 * 1024)
        private val chunk = java.nio.ByteBuffer.wrap(buffer)

        fun dir(name: String, mode: Int, mtime: Long) = header(name, '5', 0, mode, mtime, "")
        fun symlink(name: String, target: String, mtime: Long) = header(name, '2', 0, 511, mtime, target)

        fun bytes(name: String, data: ByteArray, mode: Int, mtime: Long) {
            header(name, '0', data.size.toLong(), mode, mtime, "")
            out.write(data); pad(data.size.toLong())
        }

        /** No completion padding or silent truncation if the file changes during export. */
        fun file(name: String, path: Path, size: Long, mode: Int, mtime: Long) {
            if (size > limits.entryBytes) throw Violation("fichero demasiado grande para una copia: $name")
            header(name, '0', size, mode, mtime, "")
            var left = size
            // Match the ZIP reader on Android. Never follow a final symlink and
            // validate the opened file, not just the preceding directory entry.
            Files.newByteChannel(path, java.nio.file.StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS).use { input ->
                if (input.size() != size) throw Violation(FILE_CHANGED)
                while (left > 0) {
                    checkCopyActive()
                    chunk.clear()
                    chunk.limit(minOf(buffer.size.toLong(), left).toInt())
                    val n = input.read(chunk)
                    if (n <= 0) throw Violation(FILE_CHANGED)
                    out.write(buffer, 0, n)
                    left -= n
                }
                chunk.clear()
                chunk.limit(1)
                if (input.read(chunk) != -1 || input.size() != size) throw Violation(FILE_CHANGED)
            }
            pad(size)
        }

        fun finish() {
            if (total > limits.totalBytes) throw Violation("Linux ocupa demasiado para una copia")
            out.write(endBlocks)
        }

        // Import counts physical tar records, including PAX entries, padding and both end blocks.
        private fun countRecord(size: Long) {
            if (++entries > limits.entries) throw Violation("demasiados ficheros para una copia")
            total += BLOCK + TarExtractor.padded(size)
            if (total > limits.totalBytes) throw Violation("Linux ocupa demasiado para una copia")
        }

        private fun header(name: String, type: Char, size: Long, mode: Int, mtime: Long, link: String) {
            val nb = name.toByteArray(Charsets.UTF_8)
            val lb = link.toByteArray(Charsets.UTF_8)
            if (nb.size > limits.pathBytes || lb.size > limits.pathBytes) throw Violation("ruta demasiado larga para una copia: $name")
            if (size < 0 || size > limits.entryBytes) throw Violation("fichero demasiado grande para una copia")
            countRecord(size)
            if (nb.size > 100 || lb.size > 100) {
                val sb = StringBuilder()
                if (nb.size > 100) sb.append(paxRecord("path", name))
                if (lb.size > 100) sb.append(paxRecord("linkpath", link))
                val pax = sb.toString().toByteArray(Charsets.UTF_8)
                if (pax.size > limits.metaBytes) throw Violation("cabecera demasiado grande para una copia")
                countRecord(pax.size.toLong())
                out.write(block("././@PaxHeader".toByteArray(), 'x', pax.size.toLong(), 420, mtime, ByteArray(0)))
                out.write(pax); pad(pax.size.toLong())
            }
            out.write(block(if (nb.size > 100) nb.copyOf(100) else nb, type, size, mode, mtime,
                if (lb.size > 100) lb.copyOf(100) else lb))
        }

        private fun pad(size: Long) {
            val p = ((BLOCK - size % BLOCK) % BLOCK).toInt()
            if (p > 0) out.write(endBlocks, 0, p)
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
                require(s.length <= len - 1) { "un campo del tar no cabe" }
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
        // A Debian import reads thousands of small entries. Reuse these even for padding.
        private val buf = ByteArray(64 * 1024)
        private val h = ByteArray(BLOCK)

        fun next(): Entry? {
            skipRest()
            var longName: String? = null; var longLink: String? = null
            var pax: Map<String, String> = emptyMap()
            while (true) {
                checkCopyActive()
                if (!TarExtractor.readFully(input, h)) throw Violation("copia incompleta")
                if (h.all { it == 0.toByte() }) { ended = true; return null }
                if (!TarExtractor.checksumOk(h)) throw Violation("copia dañada (cabecera incorrecta)")
                if (++entries > limits.entries) throw Violation("demasiadas entradas en la copia")
                val type = h[156].toInt().toChar()
                val rawSize = TarExtractor.parseOctal(h, 124, 12)
                when (type) {
                    'x', 'L', 'K' -> {
                        if (rawSize < 0 || rawSize > limits.metaBytes) throw Violation("copia dañada (cabecera demasiado grande)")
                        val b = ByteArray(rawSize.toInt())
                        if (!TarExtractor.readFully(input, b) && b.isNotEmpty()) throw Violation("copia incompleta")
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
                        if (rawSize < 0 || rawSize > limits.metaBytes) throw Violation("copia dañada (cabecera demasiado grande)")
                        discard(TarExtractor.padded(rawSize)); continue
                    }
                }
                val size = pax["size"]?.let { it.toLongOrNull() ?: throw Violation("copia dañada (tamaño incorrecto)") } ?: rawSize
                if (size < 0 || size > limits.entryBytes) throw Violation("fichero demasiado grande en la copia")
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
            if (b.isNotEmpty() && !TarExtractor.readFully(input, b)) throw Violation("copia incompleta")
            left = 0
            return b
        }

        fun copyTo(out: OutputStream, size: Long) {
            require(size == left)
            while (left > 0) {
                checkCopyActive()
                val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                if (n <= 0) throw Violation("copia incompleta")
                out.write(buf, 0, n); left -= n
            }
        }

        fun skipRest() { discard(left + padLeft); left = 0; padLeft = 0 }

        /** Fuerza la comprobación CRC de GZIP. Nuestras copias llevan dos bloques TAR de cierre. */
        fun drain(backup: Boolean = false) {
            if (!ended) throw Violation("copia incompleta")
            var trailing = 0L
            while (true) {
                checkCopyActive()
                when (val n = input.read(buf)) {
                    -1 -> {
                        if (backup && (trailing < BLOCK || trailing % BLOCK != 0L)) throw Violation("copia incompleta")
                        return
                    }
                    0 -> throw Violation("copia incompleta")
                    else -> if (backup) {
                        for (i in 0 until n) if (buf[i] != 0.toByte()) throw Violation("hay datos inesperados tras el final de la copia")
                        trailing += n
                    }
                }
            }
        }

        private fun discard(n: Long) {
            var r = n
            while (r > 0) {
                checkCopyActive()
                val k = input.read(buf, 0, minOf(buf.size.toLong(), r).toInt())
                if (k <= 0) throw Violation("copia incompleta")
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
        private const val FILE_CHANGED = "Un archivo cambió durante la copia. Descarta la copia incompleta y vuelve a intentarlo sin modificar los archivos."
        const val DEFAULT_DISTRO = RootfsSpec.DEFAULT_ID
        /** Solo se importan distros permitidas que esta versión sabe montar. */
        val DEFAULT_SUPPORTED: Set<String> = RootfsSpec.ALL.map { it.id }.toSet() intersect BackupRules.ALLOWED_DISTROS
        private const val BLOCK = 512
        private const val PREVIOUS = ".restore-previous"
        private const val STAGED = ".new-markers"
        private const val OLD_PREFIX = ".rootfs-old-"
    }
}

/** Do not clear the interrupt flag. A restore already in its final swap must finish or roll back. */
internal fun checkCopyActive() {
    if (Thread.currentThread().isInterrupted) throw java.io.InterruptedIOException("Copia interrumpida")
}
