// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.full.linux

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.nivoshell.penguinshell.api.DesktopSetup
import org.nivoshell.penguinshell.api.DesktopSetup.*
import java.io.File
import java.nio.file.Files

class DesktopProgramsTest {
    @get:Rule val tmp = TemporaryFolder()
    private val told = ArrayList<DesktopSetup>()
    private val ran = ArrayList<String>()
    private var added = 0

    private fun mark(root: File, part: String) {
        File(root, "var/lib/penguinshell").mkdirs()
        File(root, "var/lib/penguinshell/$part-1").writeText("")
    }

    private fun install(root: File, room: Long = DesktopPrograms.ROOM, unpack: () -> Unit = {}, run: (String) -> Int) =
        DesktopPrograms.install(root, room, unpack, { ran += it; run(it) }, { added++ }, { told += it })

    @Test fun addsSoundFirstAndNeverRepeatsWhatIsDone() {
        val root = tmp.newFolder("debian")
        install(root) { mark(root, it); 0 }
        assertEquals(listOf("sound", "browser"), ran)
        assertEquals(listOf(Adding, Added), told)
        assertEquals(2, added)
        // Whoever removes Firefox later does not get it back.
        install(root) { error("not again") }
        assertEquals(2, ran.size)
        assertEquals(2, told.size)
    }

    @Test fun aFailureKeepsTheRestAndIsTriedAgain() {
        val root = tmp.newFolder("debian")
        install(root) { if (it == "browser") { mark(root, it); 0 } else 100 }
        assertEquals(listOf(Adding, Failed), told)
        assertEquals(1, added)
        assertEquals(listOf("sound"), DesktopPrograms.missing(root))
        // Without its mark a part is not done, whatever apt answered.
        install(root) { 0 }
        assertEquals(Failed, told.last())
        install(root, unpack = { throw java.io.IOException("no space") }) { mark(root, it); 0 }
        assertEquals(Failed, told.last())
        assertEquals(listOf("sound", "browser", "sound"), ran)
    }

    @Test fun touchesNothingWithoutRoom() {
        val root = tmp.newFolder("debian")
        install(root, room = DesktopPrograms.ROOM - 1, unpack = { error("no") }) { error("no") }
        assertEquals(listOf(NoRoom), told)
    }

    @Test fun marksAreFilesAndNotLinks() {
        val root = tmp.newFolder("debian")
        File(root, "var/lib/penguinshell").mkdirs()
        Files.createSymbolicLink(File(root, "var/lib/penguinshell/sound-1").toPath(), tmp.newFile().toPath())
        assertEquals(DesktopPrograms.PARTS, DesktopPrograms.missing(root))
    }

    @Test fun clearsAnEarlierAttemptButNeverFollowsALink() {
        val desk = tmp.newFolder("desk")
        File(desk, "programs").mkdir()
        File(desk, "programs/old.deb").writeText("x")
        val empty = java.io.ByteArrayInputStream(ByteArray(1024))
        assertEquals(0, DesktopPrograms.unpack(empty, desk).list()!!.size)
        val outside = tmp.newFolder("outside")
        File(outside, "keep").writeText("x")
        File(desk, "programs").delete()
        Files.createSymbolicLink(File(desk, "programs").toPath(), outside.toPath())
        assertTrue(runCatching { DesktopPrograms.clean(desk) }.isFailure)
        assertTrue(File(outside, "keep").exists())
    }

    @Test fun onlyRunsTheKnownParts() {
        assertEquals("exec /bin/bash /mnt/desk/programs-xfce sound", DesktopPrograms.script("sound"))
        assertTrue(runCatching { DesktopPrograms.script("sound; id") }.isFailure)
    }
}
