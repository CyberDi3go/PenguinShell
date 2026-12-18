// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.full.linux

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption.*
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.PosixFilePermissions
import org.nivoshell.penguinshell.api.HomeDocuments
import org.nivoshell.penguinshell.api.HomeEntry
import org.nivoshell.penguinshell.api.HomeListing
import org.nivoshell.penguinshell.api.HomeSpaceException

private typealias Folder = SecureDirectoryStream<Path>

/** File operations never pass a command to a shell. Each open is relative to a pinned directory. */
internal class HomeExchange(private val distro: Path, private val user: String) : HomeDocuments {
    init { require(LinuxUser.isValid(user)) }

    private fun visible(s: String) = s.length <= 255 && s.isNotBlank() && !s.startsWith('.') && s == s.trim() &&
        s.toByteArray().size <= 255 && s.none { it.isISOControl() || it in "/\\:\uFFFD" ||
            it.category == CharCategory.FORMAT || it.code == 0x2028 || it.code == 0x2029 }

    private fun part(name: String): Path {
        require(visible(name))
        return distro.fileSystem.getPath(name)
    }

    private fun Folder.identity(): Any = getFileAttributeView(BasicFileAttributeView::class.java)
        ?.readAttributes()?.fileKey() ?: throw IOException()

    private fun Folder.attrs(file: Path): BasicFileAttributes =
        getFileAttributeView(file, BasicFileAttributeView::class.java, NOFOLLOW_LINKS)?.readAttributes()
            ?: throw IOException()

    private fun Folder.entry(name: Path): HomeEntry? {
        val a = attrs(name)
        if (!a.isRegularFile && !a.isDirectory) return null
        return HomeEntry(name.toString(), a.isDirectory, a.size(), a.lastModifiedTime().toMillis(),
            a.fileKey() ?: throw IOException())
    }

    private fun <T> inside(path: List<HomeEntry>, homeKey: Any?, run: (Folder, Any) -> T): T {
        require(path.size <= 32)
        fun visit(dir: Folder, key: Any, index: Int): T {
            if (index == path.size) return run(dir, key)
            val item = path[index]
            require(item.folder)
            return dir.newDirectoryStream(part(item.name), NOFOLLOW_LINKS).use { sub ->
                if (sub.identity() != item.identity) throw IOException()
                visit(sub, key, index + 1)
            }
        }
        return Files.newDirectoryStream(distro).use { stream ->
            val base = stream as? Folder ?: throw IOException()
            base.newDirectoryStream(part("rootfs"), NOFOLLOW_LINKS).use { root ->
                root.newDirectoryStream(part("home"), NOFOLLOW_LINKS).use { homes ->
                    homes.newDirectoryStream(part(user), NOFOLLOW_LINKS).use { home ->
                        val key = home.identity()
                        if (homeKey != null && homeKey != key) throw IOException()
                        visit(home, key, 0)
                    }
                }
            }
        }
    }

    override fun list(path: List<HomeEntry>, homeKey: Any?): HomeListing = inside(path, homeKey) { dir, key ->
        val rows = ArrayList<HomeEntry>()
        var limited = false
        var visited = 0
        for (pathInDir in dir) {
            if (++visited > 10000 || rows.size == 2000) { limited = true; break }
            val name = pathInDir.fileName
            if (!visible(name.toString())) continue
            try {
                dir.entry(name)?.let { rows.add(it) }
            } catch (_: NoSuchFileException) { /* removed while enumerating */ }
        }
        rows.sortWith(compareByDescending<HomeEntry> { it.folder }.thenByDescending { it.modified }.thenBy { it.name })
        HomeListing(path.toList(), rows, limited, key)
    }

    override fun send(folder: HomeListing, entry: HomeEntry, out: OutputStream, progress: (Long) -> Unit) {
        require(!entry.folder && entry in folder.entries)
        inside(folder.path, folder.homeKey) { dir, _ ->
            val file = part(entry.name)
            if (dir.entry(file) != entry) throw IOException()
            dir.newByteChannel(file, setOf(READ, NOFOLLOW_LINKS)).use { source ->
                if (source.size() != entry.size || dir.entry(file) != entry) throw IOException()
                val buffer = ByteBuffer.allocate(65536)
                try {
                    var copied = 0L
                    progress(copied)
                    while (copied < entry.size) {
                        buffer.clear()
                        buffer.limit(minOf(buffer.capacity().toLong(), entry.size - copied).toInt())
                        val n = source.read(buffer)
                        if (n <= 0) throw IOException()
                        out.write(buffer.array(), 0, n)
                        copied += n
                        progress(copied)
                    }
                    out.flush()
                    if (source.size() != copied || dir.entry(file) != entry) throw IOException()
                } finally {
                    buffer.array().fill(0)
                }
            }
        }
    }

    private fun space(bytes: Long) {
        if (distro.toFile().usableSpace - (64L shl 20) < bytes) throw HomeSpaceException()
    }

    private fun candidate(name: String, number: Int): Path {
        if (number == 0) return part(name)
        val dot = name.lastIndexOf('.').takeIf { it > 0 && name.length - it <= 16 } ?: name.length
        val suffix = " ($number)" + name.substring(dot)
        var prefix = name.take(dot)
        while ((prefix + suffix).toByteArray().size > 255) {
            prefix = prefix.dropLast(1)
            if (prefix.lastOrNull()?.isHighSurrogate() == true) prefix = prefix.dropLast(1)
        }
        return part(prefix + suffix)
    }

    override fun save(folder: HomeListing, name: String, input: InputStream, expected: Long,
                      progress: (Long) -> Unit): String = inside(folder.path, folder.homeKey) { dir, _ ->
        require(visible(name) && expected >= -1)
        space(expected.coerceAtLeast(0))
        val perms = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))
        val bytes = ByteBuffer.allocate(65536)
        val buffer = bytes.array()
        for (count in 0..999) {
            val file = candidate(name, count)
            val channel = try {
                dir.newByteChannel(file, setOf(WRITE, CREATE_NEW, NOFOLLOW_LINKS), perms)
            } catch (_: FileAlreadyExistsException) { continue }
            var key: Any? = null
            var complete = false
            try {
                channel.use { sink ->
                    key = dir.attrs(file).fileKey() ?: throw IOException()
                    var copied = 0L
                    var nextCheck = 0L
                    progress(0)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        if (n == 0 || (expected >= 0 && n > expected - copied)) throw IOException()
                        if (copied >= nextCheck) {
                            space(n.toLong())
                            nextCheck = copied + (1L shl 20)
                        }
                        bytes.clear()
                        bytes.limit(n)
                        while (bytes.hasRemaining()) if (sink.write(bytes) <= 0) throw IOException()
                        copied += n
                        progress(copied)
                    }
                    if (expected >= 0 && copied != expected) throw IOException()
                    progress(copied)
                    val after = dir.attrs(file)
                    if (!after.isRegularFile || after.fileKey() != key || after.size() != copied) throw IOException()
                }
                complete = true
                return@inside file.toString()
            } finally {
                buffer.fill(0)
                if (!complete && key != null) runCatching {
                    if (dir.attrs(file).fileKey() == key) dir.deleteFile(file)
                }
            }
        }
        throw IOException()
    }
}
