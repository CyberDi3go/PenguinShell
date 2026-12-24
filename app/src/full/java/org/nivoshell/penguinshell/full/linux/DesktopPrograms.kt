// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.api.DesktopSetup
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption

/**
 * Sound and a browser for a Debian that does not have them yet, whether it was
 * created today or long ago. The packages travel in the app, so this needs no
 * network, and apt only adds: see programs-xfce. It runs beside the open desktop.
 */
internal object DesktopPrograms {
    const val ARCHIVE = "programs.tar"
    const val FOLDER = "programs"
    /** In this order, because sound takes a moment and is missed first. */
    val PARTS = listOf("sound", "browser")
    /** The packages, once unpacked, and the programs. Apt also needs some room to work. */
    const val ROOM = 800L * 1024 * 1024

    /** A part is never offered twice, so removing Firefox is a decision that stays. */
    fun missing(rootfs: File): List<String> = PARTS.filterNot { done(rootfs, it) }

    fun done(rootfs: File, part: String): Boolean =
        Files.isRegularFile(File(rootfs, "var/lib/penguinshell/$part-1").toPath(), LinkOption.NOFOLLOW_LINKS)

    fun script(part: String): String {
        require(part in PARTS)
        return "exec /bin/bash /mnt/desk/programs-xfce $part"
    }

    /** [desk] is the private folder of the session. Whatever an earlier attempt left there goes first. */
    fun unpack(archive: InputStream, desk: File): File {
        val dir = clean(desk)
        check(dir.mkdir() && ProotCommand.safeTmpDir(desk, dir))
        TarExtractor(dir).extract(archive)
        return dir
    }

    fun clean(desk: File): File {
        val dir = File(desk, FOLDER)
        if (Files.exists(dir.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            check(ProotCommand.safeTmpDir(desk, dir))
            FileTree.deleteRecursively(dir)
        }
        return dir
    }

    /**
     * Installs what is [missing] and says how it ends. A part that fails does not
     * stop the next one. [added] runs after each one, to show it on the desktop.
     */
    fun install(rootfs: File, room: Long, unpack: () -> Unit, run: (String) -> Int, added: () -> Unit,
                tell: (DesktopSetup) -> Unit) {
        val parts = missing(rootfs)
        if (parts.isEmpty()) return
        if (room < ROOM) { tell(DesktopSetup.NoRoom); return }
        tell(DesktopSetup.Adding)
        val complete = runCatching {
            unpack()
            parts.count { part -> (run(part) == 0 && done(rootfs, part)).also { if (it) added() } } == parts.size
        }.getOrDefault(false)
        tell(if (complete) DesktopSetup.Added else DesktopSetup.Failed)
    }
}
