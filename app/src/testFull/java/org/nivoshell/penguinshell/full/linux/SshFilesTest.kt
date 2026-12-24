// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.full.linux

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

class SshFilesTest {
    @get:Rule val folder = TemporaryFolder()
    private fun home() = File(folder.root, "home/ana").apply { mkdirs() }
    private fun perms(f: File) = PosixFilePermissions.toString(Files.getPosixFilePermissions(f.toPath()))

    @Test fun creaLaCarpetaPrivadaYConservaLoDelUsuario() {
        val ssh = File(home(), ".ssh")
        assertNull(SshFiles.write(folder.root, "ana", "Host a\n"))
        assertEquals("rwx------", perms(ssh))
        assertEquals("rw-------", perms(File(ssh, "penguinshell.conf")))
        assertEquals("rw-------", perms(File(ssh, "config")))
        File(ssh, "config").appendText("Host mio\n  User ñ\n")
        val before = File(ssh, "config").readText()
        assertNull(SshFiles.write(folder.root, "ana", "Host b\n"))
        assertEquals(before, File(ssh, "config").readText())
        assertEquals("Host b\n", File(ssh, "penguinshell.conf").readText())
    }

    @Test fun nuncaSigueEnlacesNiTocaLoQueNoEsTexto() {
        val ssh = File(home(), ".ssh").apply { mkdir() }
        val outside = folder.newFile("fuera").apply { writeText("x") }
        val config = File(ssh, "config").toPath()
        Files.createSymbolicLink(config, outside.toPath())
        assertNotNull(SshFiles.write(folder.root, "ana", "Host a\n"))
        assertEquals("x", outside.readText())
        Files.delete(config)
        val raw = byteArrayOf(0x23, 0xff.toByte(), 0x0a)
        Files.write(config, raw)
        assertNotNull(SshFiles.write(folder.root, "ana", "Host a\n"))
        assertArrayEquals(raw, Files.readAllBytes(config))
    }

    @Test fun sinCarpetaPersonalNoInventaNada() {
        assertNotNull(SshFiles.write(folder.root, "ana", "x"))
        assertFalse(File(folder.root, "home/ana").exists())
    }
}
