// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.full.linux

import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.nivoshell.penguinshell.api.HomeDocuments
import org.nivoshell.penguinshell.api.HomeEntry
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.PosixFilePermissions

class HomeExchangeTest {
    @get:Rule val tmp = TemporaryFolder()
    private val distro get() = tmp.root.toPath()
    private val home get() = distro.resolve("rootfs/home/tester")
    private val docs: HomeDocuments get() = HomeExchange(distro, "tester")
    private fun root() = docs.list(emptyList())

    @Before fun initHome() {
        Files.createDirectories(home)
    }

    private fun rejected(block: () -> Unit) {
        try {
            block()
            fail("Expected the operation to be refused")
        } catch (_: IOException) {
        } catch (_: IllegalArgumentException) {
        } catch (_: IllegalStateException) {
        }
    }

    @Test fun roundTripBinaryAndEmptyFilesInSubdirectory() {
        Files.createDirectory(home.resolve("Documentos"))
        val first = root()
        val path = listOf(first.entries.single())
        assertTrue(path.single().folder)
        val payload = ByteArray(210_437).apply { java.util.Random(37).nextBytes(this) }
        for ((name, data) in listOf("Revisión 2.bin" to payload, "vacío.txt" to ByteArray(0))) {
            val folder = docs.list(path, first.homeKey)
            val actual = docs.save(folder, name, data.inputStream(), data.size.toLong()) {}
            assertEquals(name, actual)
            assertArrayEquals(data, Files.readAllBytes(home.resolve("Documentos").resolve(actual)))
            val fresh = docs.list(path, first.homeKey)
            val file = fresh.entries.single { it.name == actual }
            assertFalse(file.folder)
            assertEquals(data.size.toLong(), file.size)
            val output = ByteArrayOutputStream()
            docs.send(fresh, file, output) {}
            assertArrayEquals(data, output.toByteArray())
        }
    }

    @Test fun duplicateNamesPreserveEveryVersionEvenWithAnOldListing() {
        val listing = root()
        val versions = (1..3).map { number ->
            docs.save(listing, "report.pdf", byteArrayOf(number.toByte()).inputStream(), 1L) {}
        }
        assertEquals(3, versions.distinct().size)
        assertEquals("report.pdf", versions.first())
        versions.forEachIndexed { index, name ->
            assertArrayEquals(byteArrayOf((index + 1).toByte()), Files.readAllBytes(home.resolve(name)))
        }
    }

    @Test fun streamedImportKeepsOnlySourceBytesAndPrivatePermissions() {
        val data = ByteArray(170_333).apply { java.util.Random(39).nextBytes(this) }
        val source = object : ByteArrayInputStream(data) {
            private var part = 0
            private val chunks = intArrayOf(1, 5000, 65536, 7, 321)
            override fun read(b: ByteArray, off: Int, len: Int): Int =
                super.read(b, off, minOf(len, chunks[part++ % chunks.size]))
        }
        val name = docs.save(root(), "foto 🐧.png", source, -1) {}
        val file = home.resolve(name)
        assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(file))
        assertArrayEquals(data, Files.readAllBytes(file))
        val listing = root()
        val output = ByteArrayOutputStream()
        docs.send(listing, listing.entries.single(), output) {}
        assertArrayEquals(data, output.toByteArray())
    }

    @Test fun stalledStreamLeavesNoPartialImportAndFailedExportPreservesOriginal() {
        val stream = object : ByteArrayInputStream(ByteArray(2)) {
            override fun read(b: ByteArray, off: Int, len: Int): Int = 0
        }
        rejected { docs.save(root(), "incomplete", stream, -1) {} }
        assertTrue(root().entries.isEmpty())
        val data = ByteArray(200_000) { 11 }
        val file = Files.write(home.resolve("only copy"), data)
        val folder = root()
        val destination = object : OutputStream() {
            override fun write(b: Int) = throw IOException("Write interrupted")
        }
        rejected { docs.send(folder, folder.entries.single(), destination) {} }
        assertArrayEquals(data, Files.readAllBytes(file))
    }

    @Test fun collisionWithALinkAndLongUtf8NameKeepsItsTargetUntouched() {
        val name = "ñ".repeat(125) + ".txt"
        val target = Files.write(distro.resolve("target"), byteArrayOf(99))
        val link = Files.createSymbolicLink(home.resolve(name), target)
        val actual = docs.save(root(), name, byteArrayOf(2).inputStream(), -1L) {}
        assertTrue(Files.isSymbolicLink(link))
        assertArrayEquals(byteArrayOf(99), Files.readAllBytes(target))
        assertTrue(actual.toByteArray().size <= 255)
        assertArrayEquals(byteArrayOf(2), Files.readAllBytes(home.resolve(actual)))
    }

    @Test fun excludesHiddenFilesHiddenFoldersAndLinks() {
        Files.createDirectory(home.resolve(".private"))
        Files.write(home.resolve(".history"), byteArrayOf(1))
        Files.createSymbolicLink(home.resolve("alias"), home.resolve(".history"))
        Files.createSymbolicLink(home.resolve("shortcut"), home.resolve(".private"))
        Files.write(home.resolve("visible"), byteArrayOf(2))
        assertEquals(listOf("visible"), root().entries.map { it.name })
    }

    @Test fun refusesTraversalAndMisleadingNames() {
        val listing = root()
        val data = byteArrayOf(42)
        for (name in listOf("", ".", "..", ".oculto", "../fuera", "a/b", "a\\b", "a\nb", "a\u202eb", "a\ufffdb")) {
            rejected { docs.save(listing, name, data.inputStream(), 1L) {} }
        }
        assertFalse(Files.exists(home.parent.resolve("fuera")))
        Files.newDirectoryStream(home).use { assertFalse(it.iterator().hasNext()) }
    }

    @Test fun homeCannotBeASymbolicLinkOrAReplacement() {
        val before = root()
        val original = Files.move(home, distro.resolve("old"))
        Files.createSymbolicLink(home, original)
        rejected { root() }
        Files.delete(home)
        Files.createDirectory(home)
        rejected { docs.list(emptyList(), before.homeKey) }
        rejected { docs.save(before, "file", byteArrayOf(1).inputStream(), 1L) {} }
        assertFalse(Files.exists(home.resolve("file")))
    }

    @Test fun staleFolderDoesNotRedirectImportToANewFolderOrLink() {
        val target = Files.createDirectory(home.resolve("work"))
        val before = root()
        val path = listOf(before.entries.single())
        val selected = docs.list(path, before.homeKey)
        Files.move(target, home.resolve("moved"))
        val other = Files.createDirectory(distro.resolve("other"))
        Files.createSymbolicLink(target, other)
        rejected { docs.list(path, before.homeKey) }
        rejected { docs.save(selected, "item", byteArrayOf(1).inputStream(), 1L) {} }
        assertFalse(Files.exists(other.resolve("item")))
        Files.delete(target)
        Files.createDirectory(target)
        rejected { docs.list(path, before.homeKey) }
        rejected { docs.save(selected, "item", byteArrayOf(1).inputStream(), 1L) {} }
        assertFalse(Files.exists(target.resolve("item")))
    }

    @Test fun manuallySuppliedPathCannotReachAnAncestorEvenWithItsIdentity() {
        val parent = Files.readAttributes(home.parent, BasicFileAttributes::class.java)
        val path = listOf(HomeEntry("..", true, 0L, 0L, checkNotNull(parent.fileKey())))
        rejected { docs.list(path, root().homeKey) }
    }

    @Test fun refusesReplacedFileEvenWithIdenticalSizeAndModificationTime() {
        val data = Files.write(home.resolve("file"), byteArrayOf(1))
        val time = Files.getLastModifiedTime(data)
        val selected = root()
        Files.move(data, home.resolve("original"))
        Files.write(data, byteArrayOf(2))
        Files.setLastModifiedTime(data, time)
        val out = ByteArrayOutputStream()
        rejected { docs.send(selected, selected.entries.single(), out) {} }
        assertEquals(0, out.size())
    }

    @Test fun refusesChangedOrRelinkedFileBeforeWritingAnyBytes() {
        val data = Files.write(home.resolve("file"), byteArrayOf(1))
        val selected = root()
        val out = ByteArrayOutputStream()
        Files.write(data, byteArrayOf(1, 2))
        rejected { docs.send(selected, selected.entries.single(), out) {} }
        Files.delete(data)
        Files.createSymbolicLink(data, Files.write(distro.resolve("other"), byteArrayOf(3)))
        rejected { docs.send(selected, selected.entries.single(), out) {} }
        assertEquals(0, out.size())
    }

    @Test fun truncatedOrCancelledImportLeavesNoPartialFiles() {
        val data = ByteArray(225_000) { 5 }
        rejected { docs.save(root(), "short", data.inputStream(), data.size + 1L) {} }
        rejected { docs.save(root(), "long", data.inputStream(), data.size - 1L) {} }
        var interrupted = false
        rejected {
            docs.save(root(), "stop", data.inputStream(), data.size.toLong()) { count ->
                if (count > 0) {
                    interrupted = true
                    throw IOException("cancelled")
                }
            }
        }
        assertTrue(interrupted)
        Files.newDirectoryStream(home).use { assertFalse(it.iterator().hasNext()) }
    }

    @Test fun cancellationPreservesAReplacementCreatedDuringTheCopy() {
        val target = home.resolve("report")
        val replacement = byteArrayOf(42)
        rejected {
            docs.save(root(), "report", byteArrayOf(1).inputStream(), 1L) { count ->
                if (count > 0) {
                    Files.move(target, home.resolve("moved"))
                    Files.write(target, replacement)
                    throw IOException("cancelled")
                }
            }
        }
        assertArrayEquals(replacement, Files.readAllBytes(target))
    }

    @Test fun refusesToReportSuccessWhenAFileChangesDuringExport() {
        val target = Files.write(home.resolve("report"), ByteArray(200_000))
        val selected = root()
        val output = ByteArrayOutputStream()
        rejected {
            docs.send(selected, selected.entries.single(), output) { count ->
                if (count > 0) Files.write(target, byteArrayOf(2))
            }
        }
        assertTrue(output.size() > 0)
    }
}
