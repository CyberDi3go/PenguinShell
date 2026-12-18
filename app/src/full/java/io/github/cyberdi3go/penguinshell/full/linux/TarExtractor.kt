package io.github.cyberdi3go.penguinshell.full.linux

import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermission
import java.util.zip.GZIPInputStream

/**
 * Extrae un tar (ustar/GNU/pax) dentro de [root] sin salir de ella.
 * - Rutas absolutas o con «..» se rechazan.
 * - Nunca escribe a través de un symlink ya extraído.
 * - Los symlinks se crean tal cual (los resuelve proot dentro del rootfs).
 * - Los hardlinks se copian: en los datos de una app Android link() está prohibido.
 * - Dispositivos y FIFOs se ignoran (proot monta /dev).
 */
class TarExtractor(private val root: File) {

    class TarException(message: String) : IOException(message)

    data class Stats(var files: Int = 0, var dirs: Int = 0, var symlinks: Int = 0, var hardlinks: Int = 0, var skipped: Int = 0)

    @Volatile var cancelled = false

    fun extractGzip(input: InputStream): Stats = GZIPInputStream(input, 64 * 1024).use { extract(it) }

    fun extract(input: InputStream): Stats {
        val rootPath = root.toPath().toAbsolutePath().normalize()
        Files.createDirectories(rootPath)
        val stats = Stats()
        val header = ByteArray(BLOCK)
        var longName: String? = null
        var longLink: String? = null
        var paxPath: String? = null
        var paxLink: String? = null
        var paxSize: Long? = null
        val dirModes = ArrayList<Pair<Path, Int>>()
        var entries = 0

        while (true) {
            if (cancelled) throw IOException("cancelled")
            if (!readFully(input, header)) break // fin sin bloques de cierre: se acepta
            if (header.all { it == 0.toByte() }) break
            if (!checksumOk(header)) throw TarException("bad header checksum")
            if (++entries > MAX_ENTRIES) throw TarException("too many entries")

            val type = header[156].toInt().toChar()
            var size = paxSize ?: parseOctal(header, 124, 12)
            if (size < 0 || size > MAX_ENTRY_SIZE) throw TarException("bad entry size")
            val mode = parseOctal(header, 100, 8).toInt()
            val name = paxPath ?: longName ?: ustarName(header)
            val link = paxLink ?: longLink ?: cString(header, 157, 100)

            when (type) {
                'L' -> { longName = readText(input, size); continue }
                'K' -> { longLink = readText(input, size); continue }
                'x' -> {
                    val pax = parsePax(readText(input, size))
                    paxPath = pax["path"]; paxLink = pax["linkpath"]; paxSize = pax["size"]?.toLongOrNull()
                    continue
                }
                'g' -> { skip(input, padded(size)); continue }
            }
            longName = null; longLink = null; paxPath = null; paxLink = null; paxSize = null

            val target = safeResolve(rootPath, name)
            if (target == null) {
                // «./» (la propia raíz): se acepta y no se toca.
                if (normalizeName(name).isEmpty()) { skip(input, padded(size)); continue }
                throw TarException("unsafe path")
            }
            ensureNoSymlinkParents(rootPath, target)

            when (type) {
                '5' -> {
                    if (Files.isSymbolicLink(target) || (Files.exists(target, LinkOption.NOFOLLOW_LINKS) && !Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS))) {
                        Files.delete(target)
                    }
                    Files.createDirectories(target)
                    dirModes.add(target to mode)
                    stats.dirs++
                    skip(input, padded(size))
                }
                '0', '\u0000', '7' -> {
                    Files.createDirectories(target.parent)
                    deleteIfNotDir(target)
                    Files.newOutputStream(target).use { out -> copyExact(input, out, size) }
                    skip(input, padded(size) - size)
                    setMode(target, mode)
                    stats.files++
                }
                '2' -> {
                    if (link.isEmpty() || link.length > 4096 || link.contains('\u0000')) throw TarException("bad symlink")
                    Files.createDirectories(target.parent)
                    deleteIfNotDir(target)
                    Files.createSymbolicLink(target, java.nio.file.Paths.get(link))
                    stats.symlinks++
                    skip(input, padded(size))
                }
                '1' -> {
                    val src = safeResolve(rootPath, link) ?: throw TarException("unsafe hardlink")
                    ensureNoSymlinkParents(rootPath, src)
                    if (!Files.isRegularFile(src, LinkOption.NOFOLLOW_LINKS)) throw TarException("bad hardlink")
                    Files.createDirectories(target.parent)
                    deleteIfNotDir(target)
                    Files.copy(src, target)
                    copyMode(src, target)
                    stats.hardlinks++
                    skip(input, padded(size))
                }
                else -> { stats.skipped++; skip(input, padded(size)) }
            }
        }
        // Permisos de carpetas al final, por si alguna no deja escribir.
        for ((dir, m) in dirModes.asReversed()) setMode(dir, m or 0b111_000_000)
        return stats
    }

    private fun deleteIfNotDir(p: Path) {
        if (Files.isSymbolicLink(p) || Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) Files.delete(p)
        else if (Files.exists(p, LinkOption.NOFOLLOW_LINKS)) throw TarException("path is a directory")
    }

    /** Ningún componente entre la raíz y el padre de [p] puede ser un symlink. */
    private fun ensureNoSymlinkParents(rootPath: Path, p: Path) {
        var cur = p.parent
        while (cur != null && cur != rootPath && cur.startsWith(rootPath)) {
            if (Files.isSymbolicLink(cur)) throw TarException("path through symlink")
            cur = cur.parent
        }
    }

    private fun setMode(p: Path, mode: Int) {
        try { Files.setPosixFilePermissions(p, toPerms(mode and 0x1FF)) } catch (_: UnsupportedOperationException) { }
    }

    private fun copyMode(src: Path, dst: Path) {
        try { Files.setPosixFilePermissions(dst, Files.getPosixFilePermissions(src, LinkOption.NOFOLLOW_LINKS)) } catch (_: UnsupportedOperationException) { }
    }

    private fun copyExact(input: InputStream, out: java.io.OutputStream, size: Long) {
        val buf = ByteArray(64 * 1024)
        var left = size
        while (left > 0) {
            val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (n < 0) throw TarException("truncated archive")
            out.write(buf, 0, n)
            left -= n
        }
    }

    private fun skip(input: InputStream, n: Long) {
        var left = n
        val buf = ByteArray(BLOCK * 16)
        while (left > 0) {
            val r = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (r < 0) throw TarException("truncated archive")
            left -= r
        }
    }

    private fun readText(input: InputStream, size: Long): String {
        if (size > MAX_META) throw TarException("header too large")
        val b = ByteArray(size.toInt())
        if (!readFully(input, b)) throw TarException("truncated archive")
        skip(input, padded(size) - size)
        return String(b, Charsets.UTF_8).trimEnd('\u0000')
    }

    companion object {
        private const val BLOCK = 512
        private const val MAX_ENTRIES = 200_000
        private const val MAX_ENTRY_SIZE = 2L * 1024 * 1024 * 1024
        private const val MAX_META = 64 * 1024L

        fun padded(size: Long): Long = (size + BLOCK - 1) / BLOCK * BLOCK

        fun normalizeName(name: String): String =
            name.split('/').filter { it.isNotEmpty() && it != "." }.joinToString("/")

        /** Ruta dentro de la raíz, o null si es absoluta, sale con «..» o está vacía. */
        fun safeResolve(rootPath: Path, name: String): Path? {
            if (name.startsWith("/") || name.contains('\u0000') || name.contains('\\')) return null
            val parts = name.split('/').filter { it.isNotEmpty() && it != "." }
            if (parts.isEmpty() || parts.any { it == ".." }) return null
            val p = rootPath.resolve(parts.joinToString("/")).normalize()
            return if (p.startsWith(rootPath) && p != rootPath) p else null
        }

        fun parseOctal(b: ByteArray, off: Int, len: Int): Long {
            if ((b[off].toInt() and 0x80) != 0) {
                // Codificación binaria GNU (base-256) para tamaños grandes.
                var v = (b[off].toLong() and 0x7F)
                for (i in 1 until len) v = (v shl 8) or (b[off + i].toLong() and 0xFF)
                return v
            }
            var i = off
            val end = off + len
            while (i < end && (b[i] == ' '.code.toByte() || b[i] == 0.toByte())) i++
            var v = 0L
            while (i < end) {
                val c = b[i].toInt().toChar()
                if (c == ' ' || c == '\u0000') break
                if (c !in '0'..'7') throw TarException("bad number")
                v = v * 8 + (c - '0')
                i++
            }
            return v
        }

        fun checksumOk(h: ByteArray): Boolean {
            var sum = 0L
            for (i in 0 until BLOCK) sum += if (i in 148 until 156) 32 else (h[i].toInt() and 0xFF)
            return try { sum == parseOctal(h, 148, 8) } catch (_: TarException) { false }
        }

        fun cString(b: ByteArray, off: Int, len: Int): String {
            var end = off
            while (end < off + len && b[end] != 0.toByte()) end++
            return String(b, off, end - off, Charsets.UTF_8)
        }

        private fun ustarName(h: ByteArray): String {
            val name = cString(h, 0, 100)
            val magic = cString(h, 257, 6)
            if (magic == "ustar") {
                val prefix = cString(h, 345, 155)
                if (prefix.isNotEmpty()) return "$prefix/$name"
            }
            return name
        }

        fun parsePax(text: String): Map<String, String> {
            val out = HashMap<String, String>()
            var i = 0
            val bytes = text.toByteArray(Charsets.UTF_8)
            while (i < bytes.size) {
                var sp = i
                while (sp < bytes.size && bytes[sp] != ' '.code.toByte()) sp++
                val len = String(bytes, i, sp - i).toIntOrNull() ?: break
                if (len <= 0 || i + len > bytes.size) break
                val rec = String(bytes, sp + 1, i + len - sp - 2, Charsets.UTF_8)
                val eq = rec.indexOf('=')
                if (eq > 0) out[rec.substring(0, eq)] = rec.substring(eq + 1)
                i += len
            }
            return out
        }

        fun readFully(input: InputStream, b: ByteArray): Boolean {
            var off = 0
            while (off < b.size) {
                val n = input.read(b, off, b.size - off)
                if (n < 0) { if (off == 0) return false; throw EOFException() }
                off += n
            }
            return true
        }

        fun toPerms(mode: Int): Set<PosixFilePermission> {
            val s = HashSet<PosixFilePermission>()
            val all = PosixFilePermission.values() // OWNER_READ..OTHERS_EXECUTE, de mayor a menor bit
            for (i in 0 until 9) if ((mode shr (8 - i)) and 1 == 1) s.add(all[i])
            return s
        }
    }
}
