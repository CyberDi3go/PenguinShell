package io.github.cyberdi3go.penguinshell.full.linux

import io.github.cyberdi3go.penguinshell.core.BackupRules
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.Paths
import java.util.zip.GZIPInputStream

class BackupEngineTest {
    @get:Rule val tmp = TemporaryFolder()

    private val nofollow = LinkOption.NOFOLLOW_LINKS
    private fun oct(s: String) = s.toInt(8)

 /** Rootfs pequeño con lo que importa: shadow, symlinks, setuid, ruta larga y un FIFO. */
    private fun dd(linux: File, id: String = "debian") = File(linux, "distros/$id")
    private fun rootOf(linux: File, id: String = "debian") = File(dd(linux, id), "rootfs")

    private fun sampleLinux(name: String, id: String = "debian"): File {
        val linux = File(tmp.root, name)
        val r = rootOf(linux, id).toPath()
        Files.createDirectories(r.resolve("usr/bin")); Files.createDirectories(r.resolve("etc")); Files.createDirectories(r.resolve("home/user"))
        Files.write(r.resolve("usr/bin/bash"), "#!bash".toByteArray())
        Files.write(r.resolve("usr/bin/sudo"), "sudo".toByteArray())
        NioFileModes.set(r.resolve("usr/bin/sudo"), oct("4755"))
        Files.write(r.resolve("etc/passwd"), "root:x:0:0:root:/root:/bin/bash\nuser:x:1000:1000::/home/user:/bin/bash\n".toByteArray())
        Files.write(r.resolve("etc/group"), "root:x:0:\nsudo:x:27:user\n".toByteArray())
        for (s in listOf("shadow", "shadow-", "gshadow", "gshadow-")) Files.write(r.resolve("etc/$s"), "user:\$y\$SECRETHASH:1::::::\n".toByteArray())
        Files.write(r.resolve("home/user/notes.txt"), "hola".toByteArray())
        val deep = r.resolve("home/user/" + "carpeta-larga/".repeat(10))
        Files.createDirectories(deep); Files.write(deep.resolve("fichero.txt"), "deep".toByteArray())
        Files.createSymbolicLink(r.resolve("bin"), Paths.get("usr/bin"))
        Files.createSymbolicLink(r.resolve("etc/sh-link"), Paths.get("/usr/bin/bash"))
        runCatching { ProcessBuilder("mkfifo", r.resolve("home/user/pipe").toString()).start().waitFor() }
        File(dd(linux, id), "user").writeText("user\n"); File(dd(linux, id), "installed").writeText("x\n")
        return linux
    }

    private fun snapshot(root: File): Map<String, String> {
        val out = sortedMapOf<String, String>()
        if (!root.exists()) return out
        Files.walk(root.toPath()).use { s ->
            s.forEach { p ->
                val rel = root.toPath().relativize(p).toString()
                out[rel] = when {
                    Files.isSymbolicLink(p) -> "L:" + Files.readSymbolicLink(p)
                    Files.isDirectory(p, nofollow) -> "D"
                    Files.isRegularFile(p, nofollow) -> "F:" + String(Files.readAllBytes(p)) + ":" + NioFileModes.get(p)
                    else -> "O"
                }
            }
        }
        return out
    }

    private fun entryNames(gz: ByteArray): List<String> {
        val r = BackupEngine.TarReader(GZIPInputStream(gz.inputStream()), BackupRules.Limits())
        val names = ArrayList<String>()
        while (true) { names += (r.next() ?: break).name }
        return names
    }

    @Test fun exportSkipsShadowAndFifoAndKeepsSymlinks() {
        val linux = sampleLinux("a")
        val bos = ByteArrayOutputStream()
        val st = BackupEngine(linux).export(bos, "cfg".toByteArray())
        val names = entryNames(bos.toByteArray())
        assertEquals(BackupRules.MANIFEST, names.first())
        assertTrue(BackupRules.SETTINGS in names)
        assertTrue("rootfs/bin" in names)
        assertTrue(names.none { it.contains("shadow") })
        assertTrue(names.none { it.endsWith("pipe") })
        assertTrue(names.any { it.endsWith("fichero.txt") && it.length > 100 })
        assertEquals(2, st.symlinks)
    }

    @Test fun roundTrip() {
        val src = sampleLinux("src")
        val bos = ByteArrayOutputStream()
        BackupEngine(src).export(bos, "launcher-settings".toByteArray())
        val dst = sampleLinux("dst")
        Files.write(File(rootOf(dst), "home/user/only-in-old.txt").toPath(), "old".toByteArray())
        val res = BackupEngine(dst).import(bos.toByteArray().inputStream())
        assertArrayEquals("launcher-settings".toByteArray(), res.settings)
        assertEquals("debian", res.manifest.distro)

        val before = snapshot(rootOf(src)).filterKeys { !it.contains("shadow") && !it.endsWith("pipe") }
        val after = snapshot(rootOf(dst)).filterKeys { !it.contains("shadow") }
        assertEquals(before, after)
        val r = rootOf(dst).toPath()
        assertEquals("usr/bin", Files.readSymbolicLink(r.resolve("bin")).toString())
        assertEquals("/usr/bin/bash", Files.readSymbolicLink(r.resolve("etc/sh-link")).toString())
        assertEquals(oct("4755"), NioFileModes.get(r.resolve("usr/bin/sudo")))
 // shadow regenerado: cuentas bloqueadas, sin el hash viejo; las copias «-» no vuelven.
        val shadow = String(Files.readAllBytes(r.resolve("etc/shadow")))
        assertFalse(shadow.contains("SECRET"))
        assertTrue(shadow.startsWith("root:!*:") && shadow.contains("\nuser:!*:"))
        assertTrue(String(Files.readAllBytes(r.resolve("etc/gshadow"))).contains("sudo:!*::user"))
        assertFalse(Files.exists(r.resolve("etc/shadow-"), nofollow))
 // Primer arranque otra vez: sin usuario guardado; instalado; sin restos.
        assertNull(LinuxUser.read(dd(dst)))
        assertEquals("user", res.setupUser)
        assertEquals("user", LinuxUser.readSetup(dd(dst)))
        assertTrue(File(dd(dst), "installed").isFile)
        assertTrue(dst.listFiles()!!.none { it.name.startsWith(".") && it.name != ".active.tmp" })
        assertTrue(dd(dst).listFiles()!!.none { it.name.startsWith(".") })
    }

 // ------------------------------------------------------------------ imports maliciosos

    private fun base(manifest: String = "format=1\ndistro=debian\n") = TarBuilder()
        .file(BackupRules.MANIFEST, manifest)
        .file(BackupRules.SETTINGS, "cfg")
        .dir("rootfs/")
        .dir("rootfs/usr/")
        .dir("rootfs/usr/bin/")
        .file("rootfs/usr/bin/bash", "#!bash")

    private fun expectRejected(t: TarBuilder, limits: BackupRules.Limits = BackupRules.Limits(), gz: ByteArray = t.gzip()): String {
        val linux = sampleLinux("victim")
        val before = snapshot(rootOf(linux))
        val outside = File(tmp.root, "outside")
        try {
            BackupEngine(linux, limits).import(gz.inputStream())
            fail("import should fail")
        } catch (e: java.io.IOException) {
            assertEquals("rootfs untouched", before, snapshot(rootOf(linux)))
            assertEquals("user", LinuxUser.read(dd(linux)))
            assertTrue("no temp left", linux.listFiles()!!.none { it.name.startsWith(".") })
            assertTrue("no temp left", dd(linux).listFiles()!!.none { it.name.startsWith(".") })
            assertFalse(outside.exists())
            FileTree.deleteRecursively(linux)
            return e.message ?: ""
        }
        throw AssertionError()
    }

    @Test fun rejectsAbsolutePath() { expectRejected(base().file("/tmp/evil", "x")) }
    @Test fun rejectsDotDot() { expectRejected(base().file("rootfs/../../outside", "x")) }
    @Test fun rejectsEmptyName() { expectRejected(base().file("", "x")) }
 // ".." por encima de "/" se queda en "/" (semántica del kernel): solo se rechazan bucles y destinos vacíos o con NUL.
    @Test fun rejectsSymlinkLoop() { assertTrue(expectRejected(base().symlink("rootfs/home/x", "y").symlink("rootfs/home/y", "x")).contains("symlink")) }
    @Test fun rejectsAbsoluteSymlinkLoop() { assertTrue(expectRejected(base().symlink("rootfs/x", "/../x")).contains("symlink")) }
    @Test fun rejectsChainedSymlinkLoop() {
        expectRejected(base().dir("rootfs/d/").symlink("rootfs/d/a", "/d/b").symlink("rootfs/d/b", "a/.."))
    }
    @Test fun rejectsWritingThroughSymlink() { expectRejected(base().symlink("rootfs/l", "usr").file("rootfs/l/x", "x")) }
    @Test fun rejectsHardlinkOutside() { assertTrue(expectRejected(base().hardlink("rootfs/h", "../outside")).contains("hardlink")) }
    @Test fun rejectsHardlinkOutsideRootfs() { expectRejected(base().hardlink("rootfs/h", BackupRules.SETTINGS)) }
    @Test fun rejectsHardlinkMissing() { assertTrue(expectRejected(base().hardlink("rootfs/h", "rootfs/nope")).contains("missing")) }
    @Test fun rejectsHardlinkViaSymlink() { expectRejected(base().symlink("rootfs/l", "/").hardlink("rootfs/h", "rootfs/l/usr/bin/bash")) }
    @Test fun rejectsCharDevice() { assertTrue(expectRejected(base().raw("rootfs/dev/sda", '3', ByteArray(0))).contains("device")) }
    @Test fun rejectsBlockDevice() { assertTrue(expectRejected(base().raw("rootfs/dev/sda", '4', ByteArray(0))).contains("device")) }
    @Test fun rejectsFifo() { assertTrue(expectRejected(base().raw("rootfs/p", '6', ByteArray(0))).contains("FIFO")) }
    @Test fun rejectsMissingManifest() { expectRejected(TarBuilder().file(BackupRules.SETTINGS, "x").file("rootfs/usr/bin/bash", "x")) }
    @Test fun rejectsUnsupportedVersion() { assertTrue(expectRejected(base("format=9\ndistro=debian\n")).contains("format")) }
    @Test fun rejectsUnknownDistro() { expectRejected(base("format=1\ndistro=kali\n")) }
    @Test fun rejectsUnexpectedTopLevel() { expectRejected(base().file("other/x", "x")) }
    @Test fun rejectsNoBash() { expectRejected(TarBuilder().file(BackupRules.MANIFEST, "format=1\ndistro=debian\n").file(BackupRules.SETTINGS, "c").file("rootfs/etc/x", "x")) }
    @Test fun rejectsTruncated() {
        val tar = base().file("rootfs/big", "y".repeat(5000)).tar()
        val cut = tar.copyOf(tar.size - 1024 - 2048)
        val b = ByteArrayOutputStream(); java.util.zip.GZIPOutputStream(b).use { it.write(cut) }
        expectRejected(base(), gz = b.toByteArray())
    }

    @Test fun limits() {
        assertTrue(expectRejected(base().file("rootfs/a", "1").file("rootfs/b", "2"), BackupRules.Limits(entries = 6)).contains("too many"))
        assertTrue(expectRejected(base().file("rootfs/big", "x".repeat(100)), BackupRules.Limits(entryBytes = 50)).contains("too large"))
        assertTrue(expectRejected(base().file("rootfs/big", "x".repeat(20_000)), BackupRules.Limits(totalBytes = 16_000)).contains("too large"))
        assertTrue(expectRejected(base(), BackupRules.Limits(settingsBytes = 2)).contains("settings"))
        val zeros = String(CharArray(3 shl 20) { '0' })
        assertTrue(expectRejected(base().file("rootfs/zeros", zeros), BackupRules.Limits(ratioAfterBytes = 1 shl 20, maxRatio = 10)).contains("ratio"))
 // Hardlinks repetidos a un fichero grande también cuentan para el total.
        var t = base().file("rootfs/big", "x".repeat(4000))
        for (i in 0 until 5) t = t.hardlink("rootfs/h$i", "rootfs/big")
        assertTrue(expectRejected(t, BackupRules.Limits(totalBytes = 18_000)).contains("too large"))
    }

 // ------------------------------------------------------------------ usuario y cuentas del manifest

    private fun withPasswd(manifest: String, passwd: String) = TarBuilder()
        .file(BackupRules.MANIFEST, manifest)
        .file(BackupRules.SETTINGS, "cfg")
        .dir("rootfs/").dir("rootfs/usr/").dir("rootfs/usr/bin/").file("rootfs/usr/bin/bash", "#!bash")
        .dir("rootfs/etc/").file("rootfs/etc/passwd", passwd)
        .file("rootfs/etc/group", "root:x:0:\nsudo:secret:27:user\n")

    private val passwd = "root:x:0:0:root:/root:/bin/bash\n" +
        "daemon:x:1:1::/usr/sbin:/usr/sbin/nologin\n" +
        "user:x:1000:1000::/home/user:/bin/bash\n" +
        "eve::1001:1001::/home/eve:/bin/bash\n" +          // contraseña vacía en el propio passwd
        "mallory:\$6\$salt\$hash:1002:1002::/home/m:/bin/bash\n" + // hash en passwd
        "toor:x:0:0::/root:/bin/bash\n"

    @Test fun everyAccountLockedNeverEmpty() {
        val linux = File(tmp.root, "lock")
        BackupEngine(linux).import(withPasswd("format=1\ndistro=debian\nuser=user\n", passwd).gzip().inputStream())
        val etc = File(rootOf(linux), "etc")
        val names = passwd.lines().filter { it.isNotEmpty() }.map { it.substringBefore(':') }
        val shadow = etc.resolve("shadow").readText().lines().filter { it.isNotEmpty() }
        assertEquals(names, shadow.map { it.substringBefore(':') }) // una línea por cuenta
        for (l in shadow) {
            val field = l.split(':')[1]
            assertTrue(l, field == "!" || field == "!*")
        }
 // passwd y group: segundo campo siempre «x» (ni vacío ni hash).
        for (l in etc.resolve("passwd").readText().lines().filter { it.isNotEmpty() }) assertEquals(l, "x", l.split(':')[1])
        for (l in etc.resolve("group").readText().lines().filter { it.isNotEmpty() }) assertEquals(l, "x", l.split(':')[1])
        assertFalse(etc.resolve("passwd").readText().contains("hash"))
        assertTrue(etc.resolve("gshadow").readText().lines().filter { it.isNotEmpty() }.all { it.split(':')[1] == "!*" })
        assertEquals("user", LinuxUser.readSetup(dd(linux)))
    }

    @Test fun manifestUserValidated() {
 // root o formato no POSIX: se rechaza la copia.
        expectRejected(withPasswd("format=1\ndistro=debian\nuser=root\n", passwd))
        expectRejected(withPasswd("format=1\ndistro=debian\nuser=User\n", passwd))
        expectRejected(withPasswd("format=1\ndistro=debian\nuser=1abc\n", passwd))
 // uid 0 en el /etc/passwd de la copia: se rechaza.
        assertTrue(expectRejected(withPasswd("format=1\ndistro=debian\nuser=toor\n", passwd)).contains("uid 0"))
 // No está en el passwd de la copia: se ignora (el alta usa el usuario del launcher).
        val linux = File(tmp.root, "ignored")
        val res = BackupEngine(linux).import(withPasswd("format=1\ndistro=debian\nuser=ghost\n", passwd).gzip().inputStream())
        assertNull(res.setupUser)
        assertNull(LinuxUser.readSetup(dd(linux)))
    }

    @Test fun manifestDistroAllowedAndMountable() {
 // solo Debian. Una copia de Ubuntu/Fedora antigua se rechaza sin tocar nada.
        assertTrue(expectRejected(base("format=1\ndistro=arch\n")).contains("unsupported distro"))
        assertTrue(expectRejected(base("format=1\ndistro=ubuntu\n")).contains("unsupported distro"))
        assertTrue(expectRejected(base("format=1\ndistro=fedora\n")).contains("unsupported distro"))
        assertEquals(setOf("debian"), BackupEngine.DEFAULT_SUPPORTED)
    }

    @Test fun setuidKeptOrStripped() {
        val gz = base()
            .entry("rootfs/usr/bin/su", '0', "su".toByteArray(), oct("4755"), "")
            .entry("rootfs/usr/bin/bad", '0', "b".toByteArray(), oct("4777"), "")
            .entry("rootfs/usr/bin/grp", '0', "g".toByteArray(), oct("2775"), "")
            .entry("rootfs/sgid-dir/", '5', ByteArray(0), oct("2755"), "")
            .gzip()
        val linux = File(tmp.root, "fresh")
        BackupEngine(linux).import(gz.inputStream())
        val r = rootOf(linux).toPath()
        assertEquals(oct("4755"), NioFileModes.get(r.resolve("usr/bin/su")))
        assertEquals(oct("777"), NioFileModes.get(r.resolve("usr/bin/bad")))
        assertEquals(oct("775"), NioFileModes.get(r.resolve("usr/bin/grp")))
        assertEquals(oct("755"), NioFileModes.get(r.resolve("sgid-dir")))
        assertTrue(File(dd(linux), "installed").isFile)
    }

    @Test fun craftedShadowIsReplaced() {
        val gz = base().dir("rootfs/etc/").file("rootfs/etc/passwd", "root:x:0:0::/root:/bin/sh\n")
            .file("rootfs/etc/shadow", "root:KNOWNHASH:1::::::\n").gzip()
        val linux = File(tmp.root, "fresh2")
        BackupEngine(linux).import(gz.inputStream())
        val shadow = String(Files.readAllBytes(File(rootOf(linux), "etc/shadow").toPath()))
        assertFalse(shadow.contains("KNOWNHASH"))
        assertTrue(shadow.startsWith("root:!*:"))
    }

    @Test fun interruptedSwapIsRecovered() {
        val linux = sampleLinux("crash")
        val old = File(dd(linux), ".rootfs-old-1234")
        assertTrue(rootOf(linux).renameTo(old))
        Files.createDirectories(File(linux, ".import-999/rootfs").toPath())
        BackupEngine(linux).recoverLeftovers()
        assertTrue(File(rootOf(linux), "usr/bin/bash").isFile)
        assertTrue(linux.listFiles()!!.none { it.name.startsWith(".") })
        assertTrue(dd(linux).listFiles()!!.none { it.name.startsWith(".") })
    }

    @Suppress("unused") private fun p(s: String): Path = Paths.get(s)
}
