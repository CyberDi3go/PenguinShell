package org.nivoshell.penguinshell.full.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

class LinuxLogicTest {
    @get:Rule val tmp = TemporaryFolder()

 // --- Bootstrap ---
    @Test fun bootstrapEscribeConfigYQuitaSymlinks() {
        val r = tmp.newFolder("rootfs")
        File(r, "etc").mkdirs()
        val outside = tmp.newFile("outside.txt"); outside.writeText("keep")
        Files.createSymbolicLink(File(r, "etc/resolv.conf").toPath(), outside.toPath())
        Bootstrap.apply(r)
        Bootstrap.apply(r) // idempotente
        assertEquals(Bootstrap.RESOLV_CONF, File(r, "etc/resolv.conf").readText())
        assertFalse(Files.isSymbolicLink(File(r, "etc/resolv.conf").toPath()))
        assertEquals("keep", outside.readText())
        assertEquals(Bootstrap.HOSTS, File(r, "etc/hosts").readText())
        assertEquals("APT::Sandbox::User \"root\";\n", File(r, "etc/apt/apt.conf.d/99terminal-launcher").readText())
        assertTrue(File(r, "root").isDirectory)
        assertTrue(File(r, "tmp").isDirectory)
    }

    @Test(expected = java.io.IOException::class)
    fun bootstrapNoSigueEtcSymlink() {
        val r = tmp.newFolder("rootfs")
        Files.createSymbolicLink(File(r, "etc").toPath(), tmp.newFolder("elsewhere").toPath())
        Bootstrap.apply(r)
    }

 // --- proot ---
    @Test fun ordenDeProot() {
        val s = ProotCommand.build(File("/data/app/x/lib/arm64"), File("/data/user/0/p/files/linux/rootfs"), ProotCommand.tmpDir(File("/data/user/0/p/cache")))
        assertEquals("/data/app/x/lib/arm64/libproot.so", s.path)
        assertEquals(listOf("/data/app/x/lib/arm64/libproot.so", "--kill-on-exit", "--link2symlink", "-0", "-r", "/data/user/0/p/files/linux/rootfs",
            "-b", "/dev") + ProotCommand.devBinds() + listOf("-b", "/proc", "-b", "/sys", "-w", "/root"),
            s.argv.take(14 + ProotCommand.devBinds().size))
 // binds explícitos de los dispositivos básicos (solo los que existen en el host).
        assertEquals(listOf("-b", "/dev/null", "-b", "/dev/tty"), ProotCommand.devBinds { it == "/dev/null" || it == "/dev/tty" })
        assertEquals(listOf("/bin/bash", "-l"), s.argv.takeLast(2))
        assertTrue(s.argv.containsAll(listOf("/usr/bin/env", "-i", "HOME=/root", "TERM=xterm-256color")))
        assertTrue("PROOT_LOADER=/data/app/x/lib/arm64/libproot-loader.so" in s.env)
        assertTrue("PROOT_TMP_DIR=/data/user/0/p/cache/proot-tmp" in s.env)
        assertFalse(s.env.any { it.startsWith("LD_PRELOAD") || it.startsWith("LD_LIBRARY_PATH") })
        assertFalse(s.env.any { it.startsWith("PROOT_NO_SECCOMP") })
        assertTrue("GLIBC_TUNABLES=glibc.pthread.rseq=0" in s.argv)
    }

 // --- diagnóstico ---
    @Test fun mensajeAlTerminar() {
        assertEquals(null, LinuxDiagnostics.exitMessage(0, 0, ""))
        assertEquals(null, LinuxDiagnostics.exitMessage(1, 60_000, "")) // bash normal tras un fallo
        val err = (1..30).joinToString("\n") { "l$it" }
        val m = LinuxDiagnostics.exitMessage(255, 100, err)!!
        assertTrue(m, m.contains("[Linux ha terminado: código de salida 255, una señal cerró el programa de Debian]") && m.contains("linux log"))
        assertTrue(m.contains("  l30") && m.contains("  l11\n") && !m.contains("  l10\n"))
        assertTrue(LinuxDiagnostics.exitMessage(255, 100, "")!!.contains("proot no escribió nada"))
        assertTrue(LinuxDiagnostics.exitMessage(182, 100, "")!!.contains("falló el cargador"))
        assertTrue(LinuxDiagnostics.exitMessage(159, 100, "")!!.contains("SIGSYS"))
        assertTrue(LinuxDiagnostics.exitMessage(139, 600_000, "")!!.contains("SIGSEGV"))
        val log = LinuxDiagnostics.logText("t", listOf("android: x"), ProotCommand.Spec("p", listOf("p", "-r"), listOf("A=1", "PROOT_HOSTNAME=dev"), "/"),
            listOf("libproot.so: 1 bytes"), 255, 0, "proot error: boom")
        assertTrue(log.contains("código de salida: 255") && log.contains("proot error: boom") && log.contains("libproot.so: 1 bytes"))
        assertTrue(log, log.contains("host=dev"))
    }

    @Test fun logPrivadoConTopeYCola() {
        val dir = File(tmp.root, "linux")
        val log = LinuxLog(dir)
        assertEquals(null, log.tail())
        repeat(300) { log.append("line $it\n") }
        assertEquals(File(dir, "last-start.log"), log.file)
        assertEquals("rw-------", java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(log.file.toPath())))
        val t = log.tail()!!.lines()
        assertEquals(200, t.size); assertEquals("line 299", t.last())
        val big = "x".repeat(100 * 1024) + "\n"
        repeat(6) { log.append(big) }
        assertTrue(log.file.length() <= LinuxLog.MAX_BYTES)
        assertEquals(listOf("last-start.log"), dir.list()!!.toList())
    }

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private class Conn(url: String, private val body: ByteArray) : java.net.HttpURLConnection(java.net.URL(url)) {
        override fun getResponseCode() = 200
        override fun getContentLengthLong() = body.size.toLong()
        override fun getInputStream(): java.io.InputStream = body.inputStream()
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy() = false
    }

    @Test fun instalarYBorrar() {
        val gz = TarBuilder().dir("./").dir("./bin/").file("./bin/bash", "ELF", "755".toInt(8)).dir("./etc/").gzip()
        val dl = SecureDownloader(HostPolicy(RootfsSpec.ALLOWED_HOSTS)) { u -> Conn(u, gz) }
        val base = tmp.newFolder("files"); val cache = tmp.newFolder("cache")
        val inst = RootfsInstaller(base, cache, dl, size = gz.size.toLong(), sha256 = sha(gz))
        val phases = mutableListOf<RootfsInstaller.Phase>()
        inst.install { p, _ -> if (phases.lastOrNull() != p) phases += p }
        assertTrue(inst.isInstalled)
        assertEquals(RootfsInstaller.Phase.values().toList(), phases)
        assertEquals(Bootstrap.APT_CONF, File(inst.rootfs, "etc/apt/apt.conf.d/99terminal-launcher").readText())
        assertTrue(cache.listFiles()!!.isEmpty())
        inst.remove()
        assertFalse(inst.isInstalled)
        assertFalse(inst.rootfs.exists())
    }

    @Test fun directorioBaseSoloDelDueno() {
        val gz = TarBuilder().dir("./").dir("./bin/").file("./bin/bash", "ELF", "777".toInt(8))
            .dir("./tmp/", "1777".toInt(8)).dir("./etc/", "777".toInt(8)).gzip()
        val dl = SecureDownloader(HostPolicy(RootfsSpec.ALLOWED_HOSTS)) { u -> Conn(u, gz) }
        val base = tmp.newFolder("files2"); val cache = tmp.newFolder("cache2")
        val inst = RootfsInstaller(base, cache, dl, size = gz.size.toLong(), sha256 = sha(gz))
        inst.install()
        assertEquals("rwx------", java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(inst.linuxDir.toPath())))
 // Nada queda fuera del directorio base: ni en filesDir ni en la caché.
        assertEquals(listOf("linux"), base.list()!!.toList())
        assertTrue(cache.listFiles()!!.isEmpty())
 // Los ficheros que escribe el bootstrap no dan permisos a otros.
        for (f in listOf("etc/resolv.conf", "etc/hosts", "etc/apt/apt.conf.d/99terminal-launcher")) {
            val perms = Files.getPosixFilePermissions(File(inst.rootfs, f).toPath()).map { it.name }
            assertTrue(f, perms.none { it.startsWith("OTHERS") })
        }
    }

    @Test fun instalarConHashMaloNoDejaNada() {
        val gz = TarBuilder().file("bin/bash", "ELF").gzip()
        val dl = SecureDownloader(HostPolicy(RootfsSpec.ALLOWED_HOSTS)) { u -> Conn(u, gz) }
        val base = tmp.newFolder("files"); val cache = tmp.newFolder("cache")
        val inst = RootfsInstaller(base, cache, dl, size = gz.size.toLong(), sha256 = "0".repeat(64))
        try { inst.install(); throw AssertionError() } catch (_: SecureDownloader.VerifyException) { }
        assertFalse(inst.isInstalled)
        assertFalse(inst.rootfs.exists())
        assertTrue(cache.listFiles()!!.isEmpty())
    }

    @Test fun instalarSinBashFalla() {
        val gz = TarBuilder().file("etc/x", "1").gzip()
        val dl = SecureDownloader(HostPolicy(RootfsSpec.ALLOWED_HOSTS)) { u -> Conn(u, gz) }
        val inst = RootfsInstaller(tmp.newFolder("f"), tmp.newFolder("c"), dl, size = gz.size.toLong(), sha256 = sha(gz))
        try { inst.install(); throw AssertionError() } catch (e: java.io.IOException) { assertEquals("el sistema de ficheros no tiene bash", e.message) }
        assertFalse(inst.rootfs.exists())
    }

    @Test fun borrarNoSigueSymlinks() {
        val base = tmp.newFolder("files")
        val keep = tmp.newFolder("keep"); File(keep, "k").writeText("k")
        val root = File(base, "linux/rootfs"); root.mkdirs()
        Files.createSymbolicLink(File(root, "link").toPath(), keep.toPath())
        File(root, "ro").mkdirs(); File(root, "ro/f").writeText("x"); File(root, "ro").setWritable(false)
        FileTree.deleteRecursively(root)
        assertFalse(root.exists())
        assertEquals("k", File(keep, "k").readText())
    }

 // --- Sesión con un pty falso ---
    @Test fun sesionLeeEscribeYTermina() {
        val toProc = java.io.PipedOutputStream(); val procIn = java.io.PipedInputStream(toProc)
        val fromProc = java.io.PipedOutputStream(); val ourIn = java.io.PipedInputStream(fromProc)
        val done = java.util.concurrent.CountDownLatch(1)
        val signals = mutableListOf<Int>()
        val proc = object : PtyProcess {
            override val input = ourIn
            override val output = toProc
            override fun resize(rows: Int, cols: Int) {}
            override fun waitFor(): Int { done.await(); return 0 }
            override fun signal(sig: Int) { signals += sig; fromProc.close(); done.countDown() }
            override fun close() {}
        }
        val got = StringBuilder(); val exit = java.util.concurrent.CountDownLatch(1)
        val s = LinuxSession({ _, _, _ -> proc }, ProotCommand.Spec("p", listOf("p"), emptyList(), "/"), object : LinuxSession.Listener {
            override fun onOutput(bytes: ByteArray, len: Int) { synchronized(got) { got.append(String(bytes, 0, len)) } }
            override fun onExit(code: Int) { exit.countDown() }
        })
        s.start(24, 80)
        assertTrue(s.isRunning)
        s.write("ls\n"); s.interrupt()
        val buf = ByteArray(4); var n = 0
        while (n < 4) n += procIn.read(buf, n, 4 - n)
        assertEquals("ls\n\u0003", String(buf))
        fromProc.write("hi".toByteArray()); fromProc.flush()
        s.terminate()
        assertTrue(exit.await(5, java.util.concurrent.TimeUnit.SECONDS))
        assertFalse(s.isRunning)
        assertEquals(listOf(LinuxSession.SIGHUP), signals)
        assertEquals("hi", synchronized(got) { got.toString() })
    }
}
