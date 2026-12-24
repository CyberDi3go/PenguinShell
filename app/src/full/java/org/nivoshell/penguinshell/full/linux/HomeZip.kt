/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.nivoshell.penguinshell.full.linux

import java.io.FilterOutputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption.READ
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.BasicFileAttributes
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Portable documents, separate from a restorable Debian backup. No staging files or shell. */
internal object HomeZip {
    // ZipOutputStream retains central-directory metadata. Bound that, not the file contents.
    private const val MAX_ENTRIES = 50_000
    private const val MAX_NAMES = 8 * 1024 * 1024
    private const val MAX_DEPTH = 64

    /** All opens after the private distro directory are relative to a pinned directory handle. */
    fun export(distro: Path, user: String, out: OutputStream): Int {
        require(LinuxUser.isValid(user))
        checkCopyActive()
        val zip = object : ZipOutputStream(object : FilterOutputStream(out.buffered(65536)) {
            override fun write(b: ByteArray, off: Int, len: Int) = this.out.write(b, off, len)
            override fun close() = Unit
        }) {
            // Only flush on success. A failed provider write must not be retried during close.
            override fun finish() = Unit
            fun complete() { super.finish(); flush() }
        }
        zip.use {
            zip.setLevel(Deflater.BEST_SPEED)
            val writer = Writer(zip)
            Files.newDirectoryStream(distro).use { stream ->
                val dir = stream as? SecureDirectoryStream<Path> ?: throw IOException("hace falta una carpeta segura")
                dir.newDirectoryStream(distro.fileSystem.getPath("rootfs"), NOFOLLOW_LINKS).use { root ->
                    root.newDirectoryStream(distro.fileSystem.getPath("home"), NOFOLLOW_LINKS).use { homes ->
                        homes.newDirectoryStream(distro.fileSystem.getPath(user), NOFOLLOW_LINKS).use { home ->
                            writer.visit(home, "", 0)
                        }
                    }
                }
            }
            checkCopyActive()
            zip.complete()
            return writer.files
        }
    }

    private class Writer(private val zip: ZipOutputStream) {
        private val buffer = ByteBuffer.allocate(65536)
        private var entries = 0
        private var names = 0
        var files = 0
            private set

        private fun attributes(dir: SecureDirectoryStream<Path>, name: Path): BasicFileAttributes =
            dir.getFileAttributeView(name, BasicFileAttributeView::class.java, NOFOLLOW_LINKS)
                ?.readAttributes() ?: throw IOException("no se pueden leer los atributos")

        fun visit(dir: SecureDirectoryStream<Path>, prefix: String, depth: Int) {
            if (depth > MAX_DEPTH) throw IOException("demasiadas carpetas anidadas")
            val view = dir.getFileAttributeView(BasicFileAttributeView::class.java)
                ?: throw IOException("no se pueden leer los atributos")
            val before = view.readAttributes().lastModifiedTime()
            for (entry in dir) {
                checkCopyActive()
                val name = entry.fileName
                val part = name.toString()
                if (part.startsWith('.')) continue
                val attrs = attributes(dir, name)
                if (!attrs.isRegularFile && !attrs.isDirectory) continue
                if (part.isEmpty() || part.any { it == '\\' || it == ':' || it == '\uFFFD' || it.isISOControl() })
                    throw IOException("nombre que no vale en otros sistemas")
                val path = prefix + part + if (attrs.isDirectory) "/" else ""
                names += path.toByteArray().size
                if (++entries > MAX_ENTRIES || names > MAX_NAMES) throw IOException("demasiados datos en el índice del ZIP")
                zip.putNextEntry(ZipEntry(path).apply { time = attrs.lastModifiedTime().toMillis() })
                if (attrs.isDirectory) {
                    zip.closeEntry()
                    dir.newDirectoryStream(name, NOFOLLOW_LINKS).use { visit(it, path, depth + 1) }
                } else {
                    dir.newByteChannel(name, setOf(READ, NOFOLLOW_LINKS)).use { channel ->
                        var remaining = attrs.size()
                        while (remaining > 0) {
                            checkCopyActive()
                            buffer.clear()
                            buffer.limit(minOf(buffer.capacity().toLong(), remaining).toInt())
                            val n = channel.read(buffer)
                            if (n <= 0) throw IOException("el fichero ha cambiado")
                            zip.write(buffer.array(), 0, n)
                            remaining -= n
                        }
                        val after = attributes(dir, name)
                        if (!after.isRegularFile || after.fileKey() != attrs.fileKey() ||
                            after.size() != attrs.size() || channel.size() != attrs.size() ||
                            after.lastModifiedTime() != attrs.lastModifiedTime()) throw IOException("el fichero ha cambiado")
                    }
                    zip.closeEntry()
                    files++
                }
            }
            // A rename or deletion could otherwise omit a document without touching its contents.
            if (view.readAttributes().lastModifiedTime() != before) throw IOException("la carpeta ha cambiado")
        }
    }
}
