// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

internal data class IntegrityDigest(val hex: String, val bytes: Long)

internal object IntegrityModel {
    const val MAX_INPUT = 4096
    private const val HEX = "0123456789abcdef"
    private val checksum = Regex("""([0-9a-fA-F]{64})(?: [ *][^\p{Cc}\p{Cf}\p{Zl}\p{Zp}]+)?""")
    private val openssl = Regex("""(?:SHA256|SHA2-256) \([^\p{Cc}\p{Cf}\p{Zl}\p{Zp}]+\) = ([0-9a-fA-F]{64})""")
    private val grouped = Regex("""[0-9a-fA-F]{8}(?: [0-9a-fA-F]{8}){7}""")

    /** One raw, grouped, GNU or OpenSSL checksum. Never follow the embedded filename. */
    fun parse(text: String): String? {
        if (text.length > MAX_INPUT) return null
        val line = text.removePrefix("\uFEFF").trim(' ', '\t', '\r', '\n')
        if (grouped.matches(line)) return line.replace(" ", "").lowercase()
        val match = checksum.matchEntire(line) ?: openssl.matchEntire(line)
        return match?.groupValues?.get(1)?.lowercase()
    }

    /** Providers may not report a size. Read at most one byte past the limit. */
    fun readReference(source: InputStream, size: Long = -1, checkActive: () -> Unit = {}): String {
        if (size > MAX_INPUT) throw IOException("Reference too large")
        val data = ByteArray(MAX_INPUT + 1)
        var total = 0
        try {
            while (true) {
                checkActive()
                val count = source.read(data, total, data.size - total)
                checkActive()
                if (count < 0) break
                if (count == 0 || count > MAX_INPUT - total) throw IOException("Invalid reference size")
                total += count
            }
            if (size >= 0 && size != total.toLong()) throw IOException("Incomplete reference")
            return parse(data.decodeToString(0, total, throwOnInvalidSequence = true))
                ?: throw IOException("Expected one SHA-256 reference")
        } finally {
            data.fill(0)
        }
    }

    fun sha256Hex(digest: ByteArray): String = buildString(64) {
        require(digest.size == 32)
        for (value in digest) {
            append(HEX[(value.toInt() ushr 4) and 15])
            append(HEX[value.toInt() and 15])
        }
    }

    /** Untrusted provider metadata is for display only. */
    fun label(name: String?): String? = name?.take(160)?.filterNot {
        it.isISOControl() || it.category == CharCategory.FORMAT ||
            it == '\u2028' || it == '\u2029'
    }?.trim()?.takeIf { it.isNotBlank() }

    /** The caller owns the stream. Never return a digest after a short read or cancellation. */
    fun digest(
        source: InputStream,
        size: Long = -1,
        checkActive: () -> Unit = {},
        progress: (Long) -> Unit = {}
    ): IntegrityDigest {
        val sha = MessageDigest.getInstance("SHA-256")
        val block = ByteArray(64 * 1024)
        var bytes = 0L
        try {
            while (true) {
                checkActive()
                val count = source.read(block)
                checkActive()
                if (count < 0) break
                if (count == 0) throw IOException("Empty read")
                bytes += count
                if (size >= 0 && bytes > size) throw IOException("Length changed")
                sha.update(block, 0, count)
                progress(bytes)
            }
            if (size >= 0 && bytes != size) throw IOException("Incomplete read")
            return IntegrityDigest(sha256Hex(sha.digest()), bytes)
        } finally {
            block.fill(0)
        }
    }
}
