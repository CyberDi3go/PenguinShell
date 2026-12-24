package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.api.DistroInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class DistroEngineTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

 /** Conexión falsa: sin red. Apunta las URL pedidas. */
    private class Conn(url: String, private val body: ByteArray, private val log: MutableList<String>) : java.net.HttpURLConnection(java.net.URL(url)) {
        init { log += url }
        override fun getResponseCode() = 200
        override fun getContentLengthLong() = body.size.toLong()
        override fun getInputStream(): java.io.InputStream = body.inputStream()
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy() = false
    }

    private fun rootfsTar() = TarBuilder().dir("./").dir("./usr/").dir("./usr/bin/").file("./usr/bin/bash", "ELF", "755".toInt(8))
        .symlink("./bin", "usr/bin").dir("./etc/").dir("./etc/apt/").dir("./etc/apt/sources.list.d/")
        .file("./etc/apt/sources.list.d/debian.sources", "Types: deb\nURIs: http://deb.debian.org/debian\n")
        .raw("./dev/null", '3', ByteArray(0)) // los rootfs oficiales pueden traer nodos: se ignoran
        .gzip()

    @Test fun specsPinnedFromBuildDoc() {
 // solo Debian en el APK.
        assertEquals(listOf("debian"), RootfsSpec.ALL.map { it.id })
        val d = RootfsSpec.DEBIAN
        assertEquals(RootfsSpec.URL, d.url)
        assertEquals(RootfsSpec.SHA256, d.sha256)
        assertEquals(RootfsSpec.Format.TAR_GZ, d.format)
        assertEquals(RootfsSpec.Family.APT, d.family)
        assertNull(RootfsSpec.byId("ubuntu")); assertNull(RootfsSpec.byId("fedora")); assertNull(RootfsSpec.byId("arch"))
        assertTrue(HostPolicy(d.allowedHosts).isAllowed(d.url))
        assertFalse(HostPolicy(d.allowedHosts).isAllowed("https://cdimage.ubuntu.com/x"))
    }

    @Test fun badShaNeverExtracts() {
        val gz = rootfsTar()
        val dl = SecureDownloader(HostPolicy(RootfsSpec.DEBIAN.allowedHosts)) { u -> Conn(u, gz, mutableListOf()) }
        val base = tmp.newFolder("f"); val cache = tmp.newFolder("c")
        val inst = RootfsInstaller(base, cache, dl, RootfsSpec.DEBIAN, size = gz.size.toLong(), sha256 = "0".repeat(64))
        try { inst.install(); throw AssertionError() } catch (_: SecureDownloader.VerifyException) { }
        assertFalse(inst.isInstalled)
        assertFalse(inst.rootfs.exists())
        assertFalse(File(inst.distroDir, "rootfs.new").exists())
        assertTrue(cache.listFiles()!!.isEmpty())
    }

    @Test fun rootfsTarGoesThroughValidator() {
        val gz = TarBuilder().dir("./").file("./usr/bin/bash", "ELF").symlink("./etc/evil", "../etc/evil").gzip()
        val dl = SecureDownloader(HostPolicy(RootfsSpec.DEBIAN.allowedHosts)) { u -> Conn(u, gz, mutableListOf()) }
        val inst = RootfsInstaller(tmp.newFolder("f"), tmp.newFolder("c"), dl, size = gz.size.toLong(), sha256 = sha(gz))
        try { inst.install(); throw AssertionError() } catch (e: java.io.IOException) { assertTrue(e.message!!.contains("enlace")) }
        assertFalse(inst.rootfs.exists())
    }

    private fun legacy(base: File): File {
        val linux = File(base, "linux")
        File(linux, "rootfs/usr/bin").mkdirs(); File(linux, "rootfs/usr/bin/bash").writeText("ELF")
        File(linux, "rootfs/home").mkdirs(); File(linux, "rootfs/home/data.txt").writeText("keep")
        File(linux, "installed").writeText(RootfsSpec.SHA256 + "\n")
        File(linux, "net-off").writeText("off\n")
        return linux
    }

    @Test fun migrationIsIdempotentAndKeepsEverything() {
        val linux = legacy(tmp.newFolder("m"))
        val st = DistroStore(linux)
        assertTrue(st.migrateLegacy())
        assertFalse(st.migrateLegacy())
        assertTrue(st.isInstalled("debian"))
        assertEquals("keep", File(st.rootfs("debian"), "home/data.txt").readText())
        assertEquals(RootfsSpec.SHA256 + "\n", st.marker("debian").readText())
        assertFalse(File(linux, "rootfs").exists())
        assertTrue(File(linux, "net-off").isFile) // lo común se queda en linux/
        assertEquals("debian", st.active)
        assertNull(LinuxUser.read(st.dir("debian"))) // primera apertura alta
    }

    @Test fun migrationResumesAfterCrash() {
        val linux = legacy(tmp.newFolder("crash"))
        val st = DistroStore(linux)
 // Murió justo después del rename del rootfs: la marca sigue en linux/.
        st.dir("debian").mkdirs()
        assertTrue(File(linux, "rootfs").renameTo(st.rootfs("debian")))
        assertFalse(st.isInstalled("debian"))
        assertTrue(st.migrateLegacy())
        assertTrue(st.isInstalled("debian"))
        assertFalse(File(linux, "installed").exists())
        assertFalse(st.migrateLegacy())
 // Sin nada que migrar no hace nada.
        assertFalse(DistroStore(tmp.newFolder("empty")).migrateLegacy())
    }

    @Test fun migrationNeverOverwrites() {
        val linux = legacy(tmp.newFolder("both"))
        val st = DistroStore(linux)
        File(st.rootfs("debian"), "x").let { it.parentFile.mkdirs(); it.writeText("new") }
        st.migrateLegacy()
        assertEquals("keep", File(linux, "rootfs/home/data.txt").readText()) // no se borra nada
        assertEquals("new", File(st.rootfs("debian"), "x").readText())
    }

    @Test fun anInterruptedRemovalIsNeverTakenForAnInstalledDebian() {
        val linux = legacy(tmp.newFolder("half"))
        val st = DistroStore(linux)
        assertTrue(st.migrateLegacy())
        val inst = RootfsInstaller(linux.parentFile!!, tmp.newFolder("half-cache"), SecureDownloader(HostPolicy(setOf("deb.debian.org"))))
        // Android cierra la app justo cuando empieza el borrado.
        inst.detachForRemoval()
        assertFalse(inst.isInstalled)
        assertFalse(st.rootfs("debian").exists())
        assertFalse(st.heal())
        assertFalse(st.isInstalled("debian"))
        inst.remove()
        assertFalse(File(st.dir("debian"), "rootfs.new").exists())
    }

    @Test fun healMigratedR2Layout() {
        val linux = legacy(tmp.newFolder("heal"))
        val st = DistroStore(linux)
        assertTrue(st.migrateLegacy())
 // Distro activa sin fijar o apuntando a una no instalada: se fija sola a la instalada.
        File(linux, "active").delete()
        assertTrue(st.heal())
        assertEquals("debian", File(linux, "active").readText().trim())
        File(linux, "active").writeText("ubuntu\n")
        assertTrue(st.heal())
        assertEquals("debian", st.active)
 // Instalada pero sin marca: se repara sin borrar nada.
        st.marker("debian").delete()
        assertFalse(st.isInstalled("debian"))
        assertTrue(st.heal())
        assertTrue(st.isInstalled("debian"))
        assertEquals("keep", File(st.rootfs("debian"), "home/data.txt").readText())
        assertFalse(st.heal()) // idempotente
 // una carpeta antigua de Ubuntu/Fedora se informa, nunca se activa, y se borra sin tocar Debian.
        File(st.rootfs("ubuntu"), "usr/bin").mkdirs(); File(st.rootfs("ubuntu"), "usr/bin/bash").writeText("ELF")
        st.marker("ubuntu").writeText("x")
        File(linux, "active").writeText("ubuntu\n")
        assertEquals("debian", st.active)
        assertEquals(listOf("Ubuntu"), st.legacyInstalled())
        assertEquals(listOf("Ubuntu"), st.removeLegacy())
        assertTrue(st.legacyInstalled().isEmpty())
        assertTrue(st.isInstalled("debian"))
        assertEquals("keep", File(st.rootfs("debian"), "home/data.txt").readText())
    }

    private class Fake(var busy: Boolean) : LinuxCommand.Backend {
        var switched: String? = null; var install: String? = "unset"
        override fun attach(context: android.content.Context) {}
        override val isInstalled = true
        override val isBusy get() = busy
        override fun prepare(mode: LinuxCommand.Mode) {}
        override fun remove() {}
        override fun distros() = listOf(DistroInfo("debian", "Debian 13.8", installed = true, active = true, sizeBytes = 0))
        override fun switchDistro(id: String): Boolean { switched = id; return true }
        override fun prepareInstall(id: String?) { install = id }
        var legacy = listOf("Fedora")
        override fun legacyDistros() = legacy
        override fun removeLegacy(): List<String> { val g = legacy; legacy = emptyList(); return g }
    }

    @Test fun soloDebianEnLaOrdenLinux() {
        val be = Fake(busy = false)
        val c = LinuxCommand(be)
        val d = c.handle(listOf("distro")).text()
        assertTrue(d.contains("Solo se admite Debian")); assertTrue(d.contains("Fedora")); assertTrue(d.contains("linux legacy remove"))
        assertTrue(c.handle(listOf("install", "ubuntu")).text().contains("Solo se admite Debian"))
        assertNull(be.switched)
 // Borrar lo antiguo pide confirmación (dos veces) y no toca Debian.
        assertTrue(c.handle(listOf("legacy", "remove")).text().contains("otra vez para confirmar"))
        assertEquals(listOf("Fedora"), be.legacy)
        assertTrue(c.handle(listOf("legacy", "remove")).text().contains("borrado: Fedora"))
        assertTrue(be.legacy.isEmpty())
        assertTrue(c.handle(listOf("legacy")).text().contains("nada que limpiar"))
        assertTrue(c.handle(listOf("setup")).text().contains("sysadmin"))
        assertTrue(c.handle(listOf("setup", "sysadmin")).text().contains("tl-setup sysadmin"))
        assertTrue(c.handle(listOf("setup", "nope")).text().contains("perfil desconocido"))
        assertTrue(c.handle(listOf("limits")).text().contains("systemd"))
        assertFalse(c.manual.contains("ubuntu") || c.manual.contains("fedora"))
    }

    @Test fun herramientasRealesEnUsrLocalBin() {
        val root = tmp.newFolder("rf")
        File(root, "etc").mkdirs()
        Bootstrap.apply(root, caDirs = emptyList())
        val setup = File(root, "usr/local/bin/tl-setup")
        val limits = File(root, "usr/local/bin/tl-limits")
        assertTrue(setup.canExecute() && limits.canExecute())
        val s = setup.readText()
        assertTrue(s.startsWith("#!/bin/sh"))
        assertTrue(s.contains("apt-get install -y --no-install-recommends"))
        assertTrue(s.contains("openssh-client") && s.contains("rsync") && s.contains("tmux") && s.contains("jq"))
        assertTrue(limits.readText().contains("Sin systemd"))
        assertTrue(File(root, "etc/profile.d/tl-notfound.sh").readText().contains("tl-need"))
        assertTrue(File(root, "usr/local/bin/tl-need").readText().contains("systemctl|service|journalctl"))
        for (n in listOf("tl-need", "red", "tl-android")) assertTrue(n, File(root, "usr/local/bin/$n").canExecute())
        assertEquals("tl-android", java.nio.file.Files.readSymbolicLink(File(root, "usr/local/bin/lsapps").toPath()).toString())
    }

    private fun org.nivoshell.penguinshell.core.CommandResult.text() = lines.joinToString("\n") { it.text }

    @Test fun setupScriptSoloPaquetesSinHerramientasShadow() {
        val s = LinuxUser.setupScript(RootfsSpec.Family.APT)
        assertTrue(s.startsWith("set -e"))
        assertTrue(s.contains("apt-get install -y -q --no-install-recommends sudo ca-certificates"))
        assertFalse(s.contains("useradd") || s.contains("chpasswd") || s.contains("usermod") || s.contains("read -r"))
    }

    @Test fun carpetaCompartidaSinPermisos() {
        val shared = java.nio.file.Files.createTempDirectory("shared").toFile()
        val s = ProotCommand.build(java.io.File("/n"), java.io.File("/r"), java.io.File("/t"), user = "user", shared = shared)
        val i = s.argv.indexOf("${shared.absolutePath}:${ProotCommand.SHARED_GUEST}")
        org.junit.Assert.assertTrue(i > 0 && s.argv[i - 1] == "-b")
        org.junit.Assert.assertTrue(s.argv.indexOf("-w") > i) // el bind va antes de -w y del env -i
        org.junit.Assert.assertFalse(ProotCommand.build(java.io.File("/n"), java.io.File("/r"), java.io.File("/t"), user = "user").argv.any { it.endsWith(ProotCommand.SHARED_GUEST) })
        org.junit.Assert.assertTrue(ProotCommand.sharedBind(java.io.File("/no/existe")).isEmpty())
    }
}
