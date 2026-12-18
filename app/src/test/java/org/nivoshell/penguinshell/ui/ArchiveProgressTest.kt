// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.io.OutputStream

class ArchiveProgressTest {
    @Test fun countsSlicesOnlyAfterProviderAcceptsThem() {
        val progress = ArchiveProgress()
        val destination = ByteArrayOutputStream()
        val out = progress.counting(destination)
        out.write(3)
        out.write(byteArrayOf(9, 4, 5, 6), 1, 2)
        assertArrayEquals(byteArrayOf(3, 4, 5), destination.toByteArray())
        assertEquals(3L, progress.bytes)
        assertTrue(progress.finish())
        assertFalse(progress.cancel())
        assertFalse(progress.cancelled)
    }

    @Test fun failureDoesNotAdvanceTheCounter() {
        val progress = ArchiveProgress()
        val out = progress.counting(object : OutputStream() {
            override fun write(b: Int) { throw IOException() }
        })
        try { out.write(byteArrayOf(1, 2)); fail() } catch (_: IOException) { }
        assertEquals(0L, progress.bytes)
    }

    @Test fun cancellationWinsAgainstLateSuccessAndStopsFurtherWrites() {
        val progress = ArchiveProgress()
        val destination = ByteArrayOutputStream()
        val out = progress.counting(destination)
        out.write(1)
        assertTrue(progress.cancel())
        assertFalse(progress.cancel())
        assertTrue(progress.cancelled)
        assertFalse(progress.finish())
        try { out.write(2); fail() } catch (_: InterruptedIOException) { }
        try { out.write(byteArrayOf(3)); fail() } catch (_: InterruptedIOException) { }
        assertArrayEquals(byteArrayOf(1), destination.toByteArray())
    }

    @Test fun distinguishesSourceAndDestinationWithoutDisclosingPaths() {
        val denied = java.nio.file.AccessDeniedException("private-path")
        assertTrue(ExportStep.ARCHIVE.failure(denied).contains("lectura"))
        assertTrue(ExportStep.DESTINATION.failure(denied).contains("otra ubicación"))
        assertTrue(ExportStep.ARCHIVE.failure(SecurityException()).contains("destino"))
    }

    @Test fun failedExportDoesNotExposeTheProviderMessage() {
        for (step in ExportStep.entries) {
            for (cause in listOf(IOException("private-path"), SecurityException("private-path"),
                java.nio.file.AccessDeniedException("private-path"), UnsupportedOperationException("private-path"))) {
                assertFalse(step.failure(cause).contains("private-path"))
            }
        }
        assertTrue(ExportStep.DESTINATION.failure(IOException()).contains("otra ubicación"))
    }
}
