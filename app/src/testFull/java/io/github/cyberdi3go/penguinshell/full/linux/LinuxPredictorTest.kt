package io.github.cyberdi3go.penguinshell.full.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class LinuxPredictorTest {
    @get:Rule val tmp = TemporaryFolder()

    private val dirs = mapOf(
        "/root" to listOf(".bashrc", "notas.txt", "proyectos/"),
        "/root/proyectos" to listOf("web/", "app.py"),
        "/etc" to listOf("apt/", "hosts", "hostname"),
        "/usr" to listOf("bin/", "lib/", "local/"),
    )

    private fun p(history: List<String> = emptyList()) = LinuxPredictor(
        commands = { setOf("apt", "apt-get", "apt-cache", "ls", "lsblk", "cat", "git", "nano", "systemctl") },
        history = { history },
        list = { d -> dirs[d.trimEnd('/').ifEmpty { "/" }] },
    )

    @Test fun comandosDelPath() {
        assertEquals("t", p().predict("ap", null))
        assertEquals("get", p().predict("apt-", null))
        assertEquals("ano", p().predict("n", null))
        assertEquals("d", p().predict("c", null)) // cd (builtin) es favorito antes que cat
        assertNull(p().predict("zz", null))
        assertNull(p().predict("", null))
        assertNull(p().predict("   ", null))
    }

    @Test fun subcomandos() {
        assertEquals("date", p().predict("apt up", null))
        assertEquals("rade", p().predict("apt upg", null))
        assertEquals("nstall", p().predict("apt i", null))
        assertEquals("update", p().predict("apt ", null))
        assertEquals("tatus", p().predict("git s", null))
        assertEquals("atus", p().predict("systemctl st", null))
        assertEquals("t", p().predict("systemctl star", null))
        assertEquals("date", p().predict("sudo apt up", null))
        assertNull(p().predict("apt install ng", null)) // paquetes: sin rutas
    }

    @Test fun historialPrimeroYLoMasReciente() {
        val h = listOf("apt install git", "apt install nano")
        assertEquals("stall nano", p(h).predict("apt in", null))
        assertEquals("nano", p(h).predict("apt install ", null))
        assertEquals("it", p(h).predict("apt install g", null))
    }

    @Test fun rutas() {
        assertEquals("otas.txt", p().predict("cat n", null))
        assertEquals("royectos/", p().predict("cd p", "/root"))
        assertNull(p().predict("cd n", "/root")) // cd: solo carpetas
        assertEquals("app.py", p().predict("nano proyectos/", "/root"))
        assertEquals("t/", p().predict("cat /etc/ap", "/tmp"))
        assertEquals("in/", p().predict("ls /usr/b", null))
        assertEquals("royectos/", p().predict("ls ~/p", "/etc"))
        assertEquals("bashrc", p().predict("cat ~/.", null)) // ocultos solo si se pide el punto
        assertNull(p().predict("cat ~/b", null))
        assertNull(p().predict("cat \"n", null))
    }

    @Test fun nuncaDevuelveControles() {
        assertNull(p(listOf("ls\u001b[31m")).predict("ls\u001b", null))
        assertNull(p().predict("ls\n", null))
    }

    @Test fun fuenteQueFallaNoRompe() {
        val bad = LinuxPredictor({ error("x") }, { error("y") }, { error("z") })
        assertNull(bad.predict("ap", null))
        assertNull(bad.predict("cat n", "/root"))
    }

    // --- GuestFs sobre un rootfs de prueba ---
    private fun rootfs(): File {
        val r = tmp.newFolder("rootfs")
        File(r, "usr/bin").mkdirs(); File(r, "usr/sbin").mkdirs(); File(r, "etc/alternatives").mkdirs(); File(r, "root").mkdirs()
        Files.createSymbolicLink(File(r, "bin").toPath(), File("usr/bin").toPath()) // usrmerge (relativo)
        Files.createSymbolicLink(File(r, "sbin").toPath(), File("usr/sbin").toPath())
        for (n in listOf("bash", "apt", "mawk")) File(r, "usr/bin/$n").apply { writeText("x"); setExecutable(true) }
        File(r, "usr/bin/readme").writeText("no exec")
        Files.createSymbolicLink(File(r, "etc/alternatives/awk").toPath(), File("/usr/bin/mawk").toPath()) // absoluto
        Files.createSymbolicLink(File(r, "usr/bin/awk").toPath(), File("/etc/alternatives/awk").toPath())
        File(r, "usr/sbin/adduser").apply { writeText("x"); setExecutable(true) }
        return r
    }

    @Test fun guestFsComandosYEnlaces() {
        val fs = GuestFs(rootfs())
        val c = fs.commands()
        assertTrue(c.containsAll(listOf("bash", "apt", "mawk", "awk", "adduser")))
        assertFalse("readme" in c)
    }

    @Test fun guestFsNoSaleDelRootfs() {
        val r = rootfs()
        val outside = tmp.newFolder("fuera"); File(outside, "secreto").writeText("s")
        Files.createSymbolicLink(File(r, "root/escape").toPath(), outside.toPath()) // absoluto del host
        Files.createSymbolicLink(File(r, "root/sube").toPath(), File("../../../..").toPath())
        val fs = GuestFs(r)
        assertNull(fs.list("/root/escape")) // dentro del invitado esa ruta no existe
        assertEquals(fs.resolve("/"), fs.resolve("/root/sube"))
        assertTrue(fs.resolve("/../../etc")!!.startsWith(r.toPath().toAbsolutePath()))
        assertNull(fs.list("/proc"))
        assertNull(fs.list("relativa"))
        Files.createSymbolicLink(File(r, "root/a").toPath(), File("b").toPath())
        Files.createSymbolicLink(File(r, "root/b").toPath(), File("a").toPath())
        assertNull(fs.resolve("/root/a")) // bucle
    }

    @Test fun guestFsListaEHistorial() {
        val r = rootfs()
        File(r, "root/proyectos").mkdirs()
        File(r, "root/.bash_history").writeText("#1700000000\napt update\n\nls -la\n")
        val fs = GuestFs(r)
        val l = fs.list("/root")!!
        assertTrue("proyectos/" in l)
        assertTrue(".bash_history" in l)
        assertTrue("usr/" in fs.list("/")!!)
        assertTrue("bin/" in fs.list("/")!!) // symlink a carpeta
        assertEquals(listOf("apt update", "ls -la"), fs.history())
        val pr = LinuxPredictor(fs::commands, fs::history, fs::list)
        assertEquals("-la", pr.predict("ls ", null))
        assertEquals("royectos/", pr.predict("cd p", null))
        assertEquals("sh", pr.predict("ba", null))
    }

    @Test fun bootstrapEscribeOsc7EHistorial() {
        val r = tmp.newFolder("rb")
        Bootstrap.apply(r); Bootstrap.apply(r)
        val f = File(r, "etc/profile.d/" + Bootstrap.PROFILE_NAME)
        assertEquals(Bootstrap.PROFILE, f.readText())
        val pol = File(r, "usr/sbin/policy-rc.d")
        assertEquals(Bootstrap.POLICY_RC, pol.readText())
        assertTrue(pol.canExecute())
        assertTrue(Bootstrap.PROFILE.contains("HISTCONTROL=ignorespace"))
        assertTrue(f.readText().contains("history -a"))
        assertTrue(f.readText().contains("\\033]7;file://localhost%s\\007"))
    }
}
