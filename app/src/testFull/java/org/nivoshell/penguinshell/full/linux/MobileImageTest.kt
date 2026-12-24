package org.nivoshell.penguinshell.full.linux

import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.attribute.FileTime
import java.util.zip.ZipFile
import org.junit.Test
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class MobileImageTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun desktopPreservesProcAndUsesPrivateShm() {
        val desk=tmp.newFolder("desk")
        val prefix=desk.absolutePath
        val common=listOf("-b","$prefix:/mnt/desk","-b","$prefix/shm:/dev/shm",
            "-b","$prefix/input:/dev/input","-b","$prefix/x11:/tmp/.X11-unix","-b","$prefix/ps-pad.so:/usr/local/lib/ps-accept.so")
        assertEquals(common,ProotCommand.desktopBinds(desk,true))
        assertEquals(common+listOf("-b","$prefix/version:/proc/version"),ProotCommand.desktopBinds(desk,false))
        assertTrue(runCatching { ProotCommand.desktopBinds(File(desk,"unsafe:mount"),false) }.isFailure)
    }

    @Test fun keepsExistingPackageToolsAndRefusesSymlinkDestinations() {
        val dir=tmp.newFolder("bin")
        val apt=File(dir, "apt")
        MobilePackages.install(dir)
        assertTrue(apt.canExecute())
        assertEquals(MobilePackages.apt, apt.readText())
        apt.writeText("custom")
        MobilePackages.install(dir)
        assertEquals("custom", apt.readText())
        assertTrue(apt.delete())
        val external=tmp.newFile("outside").apply { writeText("unchanged") }
        java.nio.file.Files.createSymbolicLink(apt.toPath(), external.toPath())
        MobilePackages.install(dir)
        assertTrue(java.nio.file.Files.isSymbolicLink(apt.toPath()))
        assertEquals("unchanged", external.readText())
    }

    @Test fun extractRealImageCreateLocalAccountAndRestoreBackup() {
        val path = System.getenv("PENGUIN_IMAGE")
        assumeTrue(!path.isNullOrEmpty())
        val image = File(requireNotNull(path))
        assertTrue(image.isFile)
        val engine = BackupEngine(tmp.newFolder("linux"))
        val root = engine.store.rootfs("debian")
        try {
            prepareImage(image, root)
            engine.store.marker("debian").writeText("installed\n")
            LinuxUser.write(engine.store.dir("debian"), "nivotest")
            roundTrip(engine)
        } finally {
            FileTree.deleteRecursively(engine.linuxDir)
        }
    }

    private fun prepareImage(image: File, root: File) {
        image.inputStream().buffered(262144).use {
            SafeTarExtractor().extract(it, root.toPath(), backup = false)
        }
        Bootstrap.apply(root, caDirs = emptyList())
        val bashrc = File(root,"etc/bash.bashrc").readText()
        assertTrue(bashrc.contains(MobilePackages.terminal))
        assertEquals(MobilePackages.apt, File(root,"usr/local/bin/apt").readText())
        val sources = File(root,"etc/apt/sources.list.d/debian.sources").readText()
        assertTrue(sources.contains("https://deb.debian.org/"))
        assertFalse(sources.lineSequence().any { it.startsWith("URIs: http://") })
        assertTrue(sources.contains("Signed-By: /usr/share/keyrings/debian-archive-keyring.pgp"))
        val machine = File(root, "etc/machine-id")
        assertTrue(machine.createNewFile())
        machine.writeText(java.util.UUID.randomUUID().toString().replace("-", "") + "\n")
        GuestAccounts.create(root, "nivotest", "\$6\$disabled\$invalid")
        assertTrue(File(root, "home/nivotest").isDirectory)
        assertTrue(File(root, "etc/passwd").readText().contains("nivotest:x:1000:1000:"))
        for (name in listOf("bash", "xfwm4", "xfce4-panel", "xfdesktop", "xfce4-terminal", "Xtigervnc", "tigervncpasswd", "mousepad", "xprop", "dbus-run-session", "setsid", "xauth", "flock", "sudo")) {
            assertTrue(name, File(root, "usr/bin/$name").canExecute())
        }
        assertFalse(File(root, "usr/share/novnc/vnc.html").exists())
        assertTrue(File(root, "usr/local/lib/ps-session.so").isFile)
    }

    /** Usa solo datos sintéticos. El TAR se transmite a disco incluso con imágenes grandes. */
    private fun roundTrip(engine: BackupEngine) {
        val distro = engine.store.dir("debian")
        val root = engine.store.rootfs("debian").toPath()
        val home = root.resolve("home/nivotest")
        val desktop = Files.createDirectories(home.resolve("Escritorio"))
        val name = "Informe " + "diseño-".repeat(16) + ".bin"
        val data = ByteArray(150_001).also { java.util.Random(37).nextBytes(it) }
        val report = Files.write(desktop.resolve(name), data)
        val script = Files.write(home.resolve("tarea.sh"), "#!/bin/sh\nexit 0\n".toByteArray())
        val config = Files.createDirectories(home.resolve(".config/xfce4"))
        val hidden = Files.write(config.resolve("test.conf"), "zoom=110\n".toByteArray())
        val link = Files.createSymbolicLink(desktop.resolve("Último"), Paths.get(name))
        val timestamp = FileTime.fromMillis(1_700_000_000_000L)
        NioFileModes.set(desktop, "750".toInt(8))
        NioFileModes.set(script, "700".toInt(8))
        NioFileModes.set(hidden, "600".toInt(8))
        Files.setLastModifiedTime(report, timestamp)
        Files.setLastModifiedTime(desktop, timestamp)

        val documents = tmp.newFile("documents.zip")
        assertTrue(documents.outputStream().use { HomeZip.export(distro.toPath(), "nivotest", it) } >= 2)
        ZipFile(documents).use { zip ->
            assertNotNull(zip.getEntry("tarea.sh"))
            assertNull(zip.getEntry("Escritorio/Último"))
            assertNull(zip.getEntry(".config/xfce4/test.conf"))
            assertArrayEquals(data, zip.getInputStream(zip.getEntry("Escritorio/$name")).use { it.readBytes() })
        }

        val settings = byteArrayOf(0, 7, 42, -1)
        val archive = tmp.newFile("backup.tar.gz")
        val stats = archive.outputStream().use { engine.export(it, settings) }
        assertTrue(stats.symlinks > 1)
        Files.delete(report)
        Files.delete(script)
        Files.delete(hidden)
        Files.delete(link)
        val imported = archive.inputStream().use { engine.import(it) }
        assertArrayEquals(settings, imported.settings)
        assertEquals("debian", imported.manifest.distro)
        assertEquals("nivotest", imported.setupUser)
        assertEquals("nivotest", LinuxUser.readSetup(distro))
        assertNull(LinuxUser.read(distro))
        assertTrue(engine.store.isInstalled("debian"))
        assertTrue(root.resolve("etc/shadow").toFile().useLines { lines -> lines.any { it.startsWith("nivotest:!*:") } })
        for (binary in listOf("bash", "xfdesktop", "xfce4-terminal", "xfwm4")) {
            assertTrue(binary, Files.isExecutable(root.resolve("usr/bin/$binary")))
        }
        assertArrayEquals(data, Files.readAllBytes(report))
        assertEquals(Paths.get(name), Files.readSymbolicLink(link))
        assertEquals("zoom=110\n", hidden.toFile().readText())
        assertEquals("#!/bin/sh\nexit 0\n", script.toFile().readText())
        assertEquals("750".toInt(8), NioFileModes.get(desktop))
        assertEquals("700".toInt(8), NioFileModes.get(script))
        assertEquals("600".toInt(8), NioFileModes.get(hidden))
        assertEquals(timestamp, Files.getLastModifiedTime(report))
        assertEquals(timestamp, Files.getLastModifiedTime(desktop))
        assertFalse(File(distro, ".restore-previous").exists())
        assertTrue(engine.linuxDir.listFiles()!!.none { it.name.startsWith(".import-") })
    }
}
