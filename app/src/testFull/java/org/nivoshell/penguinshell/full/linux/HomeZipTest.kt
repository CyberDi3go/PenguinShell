/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.nivoshell.penguinshell.full.linux

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipFile

class HomeZipTest {
    @get:Rule val tmp = TemporaryFolder()

    private val distro get() = tmp.root.toPath()
    private val home get() = distro.resolve("rootfs/home/user")

    @Test fun portableZipIncludesBothWorkflowsAndNoHiddenContentOrLinks() {
        Files.createDirectories(home.resolve("Escritorio"))
        Files.createDirectories(home.resolve("Documents/Vacía"))
        Files.createDirectories(home.resolve(".ssh"))
        Files.write(home.resolve(".ssh/config"), "private".toByteArray())
        Files.write(home.resolve("Documents/.secret"), "secret".toByteArray())
        Files.write(home.resolve(".bash_history"), "history".toByteArray())
        Files.write(home.resolve("notes.txt"), "hello".toByteArray())
        Files.write(home.resolve("vacío"), ByteArray(0))
        val data = ByteArray(170_000).apply { java.util.Random(37).nextBytes(this) }
        Files.write(home.resolve("Escritorio/Presupuesto año.ods"), data)
        Files.createSymbolicLink(home.resolve("enlace"), home.resolve(".ssh/config"))
        Files.createSymbolicLink(home.resolve("atajo"), distro)
        val zip = tmp.newFile("documents.zip")
        val n = zip.outputStream().use { HomeZip.export(distro, "user", it) }
        assertEquals(3, n)
        ZipFile(zip).use { archive ->
            assertEquals(
                setOf("Escritorio/", "Documents/", "Documents/Vacía/", "notes.txt", "vacío", "Escritorio/Presupuesto año.ods"),
                archive.entries().asSequence().map { it.name }.toSet()
            )
            assertArrayEquals(data, archive.getInputStream(archive.getEntry("Escritorio/Presupuesto año.ods")).use { it.readBytes() })
            assertEquals("hello", archive.getInputStream(archive.getEntry("notes.txt")).bufferedReader().use { it.readText() })
            assertEquals(0L, archive.getEntry("vacío").size)
        }
    }

    @Test fun homeCannotBeAnAlias() {
        Files.createDirectories(home.parent)
        Files.createSymbolicLink(home, distro)
        assertTrue(runCatching { HomeZip.export(distro, "user", ByteArrayOutputStream()) }.exceptionOrNull() is IOException)
    }

    @Test fun invalidNamesCannotProduceMisleadingPaths() {
        Files.createDirectories(home)
        Files.write(home.resolve("a\\b"), byteArrayOf(2))
        assertTrue(runCatching { HomeZip.export(distro, "user", ByteArrayOutputStream()) }.exceptionOrNull() is IOException)
    }

    @Test fun destinationFailureIsNotRetriedOrClosed() {
        Files.createDirectories(home)
        Files.write(home.resolve("notes"), byteArrayOf(1))
        val sink = object : ByteArrayOutputStream() {
            var writes = 0
            var wasClosed = false
            override fun write(b: ByteArray, off: Int, len: Int) {
                writes++
                throw IOException("provider full")
            }
            override fun close() { wasClosed = true }
        }
        val result = runCatching { HomeZip.export(distro, "user", sink) }
        assertEquals("provider full", result.exceptionOrNull()?.message)
        assertEquals(1, sink.writes)
        assertFalse(sink.wasClosed)
    }

    @Test fun detectsFolderChangesDuringStreaming() {
        Files.createDirectories(home)
        Files.write(home.resolve("data"), ByteArray(524288).apply { java.util.Random(24).nextBytes(this) })
        val sink = object : ByteArrayOutputStream() {
            override fun write(b: ByteArray, off: Int, len: Int) {
                if (size() == 0) Files.setLastModifiedTime(home, java.nio.file.attribute.FileTime.fromMillis(1000L))
                super.write(b, off, len)
            }
        }
        val result = runCatching { HomeZip.export(distro, "user", sink) }
        assertEquals("la carpeta ha cambiado", result.exceptionOrNull()?.message)
        val file = tmp.newFile("partial.zip").apply { writeBytes(sink.toByteArray()) }
        assertTrue(runCatching { ZipFile(file).use { it.size() } }.exceptionOrNull() is IOException)
    }

    @Test fun interruptionDoesNotWriteOrClearTheThreadFlag() {
        Files.createDirectories(home)
        val sink = ByteArrayOutputStream()
        Thread.currentThread().interrupt()
        val result = try {
            runCatching { HomeZip.export(distro, "user", sink) }
        } finally {
            assertTrue(Thread.interrupted())
        }
        assertTrue(result.exceptionOrNull() is java.io.InterruptedIOException)
        assertEquals(0, sink.size())
    }

    @Test fun interruptedReadDoesNotFinalizeAPartialZip() {
        Files.createDirectories(home)
        val src = home.resolve("raw")
        Files.write(src, ByteArray(524288).apply { java.util.Random(13).nextBytes(this) })
        val sink = object : ByteArrayOutputStream() {
            override fun write(b: ByteArray, off: Int, len: Int) {
                if (size() == 0) Files.write(src, byteArrayOf(1))
                super.write(b, off, len)
            }
        }
        assertTrue(runCatching { HomeZip.export(distro, "user", sink) }.exceptionOrNull() is IOException)
        val truncated = tmp.newFile("short.zip")
        truncated.writeBytes(sink.toByteArray())
        assertTrue(runCatching { ZipFile(truncated).use { it.size() } }.exceptionOrNull() is IOException)
    }
}
