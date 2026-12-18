// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CancellationException
import org.junit.Assert.*
import org.junit.Test

class IntegrityModelTest {
    private val abc = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    @Test fun emptySmallAndBinaryVectorsAreExact() {
        assertEquals(IntegrityDigest("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", 0),
            IntegrityModel.digest(ByteArray(0).inputStream(), 0))
        assertEquals(IntegrityDigest(abc, 3), IntegrityModel.digest("abc".byteInputStream(), 3))
        assertEquals(IntegrityDigest("40aff2e9d2d8922e47afd4648e6967497158785fbd1da870e7110266bf944880", 256),
            IntegrityModel.digest(ByteArray(256) { it.toByte() }.inputStream()))
    }

    @Test fun streamsUnknownSizeInBoundedBlocksAndReportsCumulativeProgress() {
        val input = object : InputStream() {
            private var remaining = 1_000_000
            override fun read(): Int = error("Use buffered reads")
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                assertTrue(len in 1..65536)
                if (remaining == 0) return -1
                val count = minOf(len, remaining, 4097)
                b.fill(97, off, off + count)
                remaining -= count
                return count
            }
        }
        var previous = 0L
        val digest = IntegrityModel.digest(input) { bytes ->
            assertTrue(bytes > previous)
            previous = bytes
        }
        assertEquals(1_000_000L, previous)
        assertEquals(IntegrityDigest("cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0",
            1_000_000), digest)
    }

    @Test fun cancellationStopsBeforeTheNextBlock() {
        val source = ByteArrayInputStream(ByteArray(200_000))
        var cancel = false
        assertThrows(CancellationException::class.java) {
            IntegrityModel.digest(source, checkActive = {
                if (cancel) throw CancellationException()
            }) { cancel = true }
        }
        assertTrue(source.available() > 0)
    }

    @Test fun neverAcceptsAnIncompleteOrChangedFileOrAStalledProvider() {
        for (size in listOf(2L, 4L)) {
            assertThrows(IOException::class.java) { IntegrityModel.digest("abc".byteInputStream(), size) }
        }
        val stalled = object : InputStream() {
            override fun read() = -1
            override fun read(b: ByteArray, off: Int, len: Int) = 0
        }
        assertThrows(IOException::class.java) { IntegrityModel.digest(stalled) }
    }

    @Test fun acceptsOneSha256sumRecordInTextOrBinaryMode() {
        assertEquals(abc, IntegrityModel.parse(" ${abc.uppercase()}\r\n"))
        assertEquals(abc, IntegrityModel.parse("$abc  descarga con espacios.tgz\n"))
        assertEquals(abc, IntegrityModel.parse("$abc *imagen.iso"))
    }

    @Test fun acceptsDisplayedGroupsOpenSslAndUtf8ChecksumFiles() {
        val grouped = abc.uppercase().chunked(8).joinToString(" ")
        val formats = listOf(grouped, "SHA256 (foto.jpg) = $abc", "SHA2-256 (vídeo (1).mp4) = $abc",
            "\uFEFF$abc  órbita 🐧.zip\r\n")
        for (record in formats) {
            val bytes = record.toByteArray()
            assertEquals(abc, IntegrityModel.parse(record))
            assertEquals(abc, IntegrityModel.readReference(bytes.inputStream(), bytes.size.toLong()))
            assertEquals(abc, IntegrityModel.readReference(bytes.inputStream()))
        }
    }

    @Test fun referenceFilesHaveAnAbsoluteByteLimitEvenForUnknownStreams() {
        val limit = IntegrityModel.MAX_INPUT
        val full = "$abc  ".padEnd(limit, 'x')
        assertEquals(abc, IntegrityModel.readReference(full.byteInputStream()))
        val oversized = ByteArrayInputStream((full + "more").toByteArray())
        assertThrows(IOException::class.java) { IntegrityModel.readReference(oversized) }
        assertEquals(3, oversized.available())
        val known = abc.byteInputStream()
        assertThrows(IOException::class.java) { IntegrityModel.readReference(known, limit + 1L) }
        assertEquals(64, known.available())
    }

    @Test fun referencesRejectTruncationAmbiguityAndInvalidEncoding() {
        assertThrows(IOException::class.java) { IntegrityModel.readReference(abc.byteInputStream(), 65) }
        val invalid = listOf("$abc  a\n$abc  b", "SHA1 (abc) = $abc", "$abc  abc\u202e.txt",
            abc.dropLast(1), "SHA256 (fake\nname) = $abc", "abc", "")
        for (record in invalid) {
            assertThrows(IOException::class.java) { IntegrityModel.readReference(record.byteInputStream()) }
        }
        val broken = "$abc  ".toByteArray() + byteArrayOf(0xff.toByte())
        assertThrows(IOException::class.java) { IntegrityModel.readReference(broken.inputStream()) }
    }

    @Test fun referencesStopWhenProviderStallsOrUserCancels() {
        val stalled = object : InputStream() {
            override fun read() = -1
            override fun read(b: ByteArray, off: Int, len: Int) = 0
        }
        assertThrows(IOException::class.java) { IntegrityModel.readReference(stalled) }
        val source = abc.byteInputStream()
        assertThrows(CancellationException::class.java) {
            IntegrityModel.readReference(source) { throw CancellationException() }
        }
        assertEquals(64, source.available())
    }

    @Test fun refusesAmbiguousMultilineOversizeOrNonHexReferences() {
        for (bad in listOf("", abc.take(63), abc + "1", "Ｇ" + abc.drop(1), "$abc filename",
            "$abc  a\n$abc  b", "$abc *a\u2028$abc *b", "$abc  " + "x".repeat(IntegrityModel.MAX_INPUT))) {
            assertNull(IntegrityModel.parse(bad))
        }
    }

    @Test fun stripsDirectionOverridesAndControlsFromProviderLabels() {
        assertEquals("archivo.zip", IntegrityModel.label("archivo\u202e.\nzip\u0000"))
        assertNull(IntegrityModel.label("\r\t\u2028"))
        assertNull(IntegrityModel.label(null))
        assertEquals(160, IntegrityModel.label("a".repeat(200))?.length)
    }
}
