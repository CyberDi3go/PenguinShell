package io.github.cyberdi3go.penguinshell.full.linux

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction

/** Decodifica UTF-8 por trozos sin cortar caracteres multibyte entre lecturas. */
class Utf8Decoder {
    private val decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPLACE)
        .onUnmappableCharacter(CodingErrorAction.REPLACE)
    private var pending = ByteBuffer.allocate(0)

    @Synchronized
    fun decode(bytes: ByteArray, len: Int = bytes.size): String {
        val input = ByteBuffer.allocate(pending.remaining() + len)
        input.put(pending).put(bytes, 0, len).flip()
        val out = CharBuffer.allocate(input.remaining() + 1)
        decoder.decode(input, out, false)
        pending = ByteBuffer.allocate(input.remaining()).put(input).also { it.flip() }
        out.flip()
        return out.toString()
    }
}
