package io.github.cyberdi3go.penguinshell.full.linux

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/** Escritor de tar mínimo (ustar) solo para los tests. */
class TarBuilder {
    private val out = ByteArrayOutputStream()

    fun file(name: String, content: String, mode: Int = "644".toInt(8)) = entry(name, '0', content.toByteArray(), mode, "")
    fun dir(name: String, mode: Int = "755".toInt(8)) = entry(name, '5', ByteArray(0), mode, "")
    fun symlink(name: String, target: String) = entry(name, '2', ByteArray(0), "777".toInt(8), target)
    fun hardlink(name: String, target: String) = entry(name, '1', ByteArray(0), "644".toInt(8), target)
    fun raw(name: String, type: Char, data: ByteArray) = entry(name, type, data, "644".toInt(8), "")

    fun entry(name: String, type: Char, data: ByteArray, mode: Int, link: String): TarBuilder {
        val h = ByteArray(512)
        put(h, 0, 100, name)
        put(h, 100, 8, "%07o".format(mode))
        put(h, 108, 8, "0000000"); put(h, 116, 8, "0000000")
        put(h, 124, 12, "%011o".format(data.size))
        put(h, 136, 12, "00000000000")
        for (i in 148 until 156) h[i] = ' '.code.toByte()
        h[156] = type.code.toByte()
        put(h, 157, 100, link)
        put(h, 257, 6, "ustar"); h[262] = 0; put(h, 263, 2, "00")
        val sum = h.sumOf { it.toInt() and 0xFF }
        put(h, 148, 8, "%06o".format(sum)); h[154] = 0; h[155] = ' '.code.toByte()
        out.write(h)
        out.write(data)
        val pad = (512 - data.size % 512) % 512
        out.write(ByteArray(pad))
        return this
    }

    fun tar(): ByteArray { out.write(ByteArray(1024)); return out.toByteArray() }

    fun gzip(): ByteArray {
        val b = ByteArrayOutputStream()
        GZIPOutputStream(b).use { it.write(tar()) }
        return b.toByteArray()
    }

    private fun put(h: ByteArray, off: Int, len: Int, s: String) {
        val b = s.toByteArray()
        require(b.size <= len)
        System.arraycopy(b, 0, h, off, b.size)
    }
}
