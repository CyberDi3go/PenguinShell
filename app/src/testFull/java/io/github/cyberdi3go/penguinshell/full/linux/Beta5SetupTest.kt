package io.github.cyberdi3go.penguinshell.full.linux

import io.github.cyberdi3go.penguinshell.api.NoLinuxProvider
import io.github.cyberdi3go.penguinshell.core.LinuxErrors
import io.github.cyberdi3go.penguinshell.ui.AppDependencies
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

/** attach en frío, alta sin herramientas shadow, sha512-crypt y errores visibles. */
class R5SetupTest {
    @get:Rule val tmp = TemporaryFolder()

    @After fun cold() { FullLinux.detachForTest() }

 // --- sha512-crypt: los tres primeros de Drepper; rounds=1400, 1000 y el largo, comprobados con crypt(3) de glibc ---
    @Test fun sha512CryptVectoresConocidos() {
        fun h(pw: String, salt: String, rounds: Int = 5000, explicit: Boolean = rounds != 5000) =
            Sha512Crypt.hash(pw.toByteArray(), salt, rounds, explicit)
        assertEquals("\$6\$saltstring\$svn8UoSVapNtMuq1ukKS4tPQd8iKwSMHWjl/O817G3uBnIFNjnQJuesI68u4OTLiBFdcbYEdFCoEOfaS35inz1",
            h("Hello world!", "saltstring"))
        assertEquals("\$6\$rounds=10000\$saltstringsaltst\$OW1/O6BYHV6BcXZu8QVeXbDWra3Oeqh0sbHbbMCVNSnCM/UrjmM0Dp8vOuZeHBy/YTBmSK6H9qs/y3RnOaw5v.",
            h("Hello world!", "saltstringsaltstring", 10000))
        assertEquals("\$6\$rounds=5000\$toolongsaltstrin\$lQ8jolhgVRVhY4b5pZKaysCLi0QBxGoNeKQzQ3glMhwllF7oGDZxUhx1yxdYcz/e1JSbq3y6JMxxl8audkUEm0",
            h("This is just a test", "toolongsaltstring", 5000, true))
        assertEquals("\$6\$rounds=1400\$anotherlongsalts\$AP.vbZcNbWD30OfPAcUJe702LINHtb7RqILoLW9vJ/DHPMJyr6a.5rQHcOzBXuDOEzAqm8/9xW6EF/z3vOBQp0",
            h("we have a short salt string but not a short password", "anotherlongsaltstring", 1400))
        assertEquals("\$6\$rounds=1000\$roundstoolow\$NvT3kRdOsPPik5TvEycCAfeyGGFzDuSSU9YsyoXmT98vKfqeKwz0VdMSZTy85LGZSqPLAvZ7G83CDGj8o2W9M/",
            h("a very much longer text to encrypt.  This one even stretches over morethan one line.", "roundstoolow", 10))
 // Contraseña > 64 bytes y UTF-8 (comprobado con crypt(3) de glibc en el entorno de pruebas).
        assertEquals("\$6\$abcdefghijklmnop\$qNPTceUSujb1F/ZCdOoAria49W4Sii0zgcIEyZaGinyfEgLxTybFPOoBivsWU6l2uIm9.vHNiM.i3ausrmn/W1",
            h("x".repeat(100) + "ä", "abcdefghijklmnop"))
        val salt = Sha512Crypt.newSalt()
        assertEquals(16, salt.length)
        assertTrue(salt.all { it.isLetterOrDigit() || it == '.' || it == '/' })
    }

    private fun rootfs(passwd: String = ROOT_PW, group: String = GROUP, shadow: String = SHADOW): File {
        val r = tmp.newFolder()
        val etc = File(r, "etc").apply { mkdirs() }
        File(etc, "passwd").writeText(passwd)
        File(etc, "group").writeText(group)
        File(etc, "shadow").writeText(shadow)
        File(etc, "gshadow").writeText("root:*::\nsudo:*::\n")
        File(etc, "skel").mkdirs(); File(etc, "skel/.bashrc").writeText("# bashrc\n")
        File(etc, "passwd.lock").writeText(""); File(etc, ".pwd.lock").writeText(""); File(etc, "shadow.lock").writeText("")
        return r
    }

    @Test fun altaEscribeCuentasSinHerramientasShadow() {
        val r = rootfs()
        val hash = Sha512Crypt.hash("pw".toByteArray(), "abcdefgh")
        GuestAccounts.create(r, "ana", hash, lastChangeDays = 20000)
        val etc = File(r, "etc")
        assertTrue(File(etc, "passwd").readLines().contains("ana:x:1000:1000::/home/ana:/bin/bash"))
        assertTrue(File(etc, "group").readLines().contains("ana:x:1000:"))
        assertTrue(File(etc, "group").readLines().contains("sudo:x:27:ana"))
        assertTrue(File(etc, "gshadow").readLines().contains("sudo:*::ana"))
        val sh = File(etc, "shadow").readLines()
        assertTrue(sh.contains("ana:$hash:20000:0:99999:7:::"))
        assertTrue(sh.first { it.startsWith("root:") }.startsWith("root:!:")) // passwd -l root
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(File(etc, "shadow").toPath())))
        assertTrue(File(r, "home/ana/.bashrc").isFile)
        assertFalse(File(etc, "passwd.lock").exists() || File(etc, ".pwd.lock").exists() || File(etc, "shadow.lock").exists())
        assertFalse(etc.listFiles()!!.any { it.name.endsWith(".tl-new") })
 // Repetir (reintento) no duplica nada.
        GuestAccounts.create(r, "ana", hash)
        assertEquals(1, File(etc, "passwd").readLines().count { it.startsWith("ana:") })
        assertEquals("sudo:x:27:ana", File(etc, "group").readLines().first { it.startsWith("sudo:") })
    }

    @Test fun uid1000DeOtroUsuarioEsErrorVisible() {
        val r = rootfs(passwd = ROOT_PW + "pepe:x:1000:1000::/home/pepe:/bin/bash\n")
        val hash = Sha512Crypt.hash("secreto".toByteArray(), "abcdefgh")
        try { GuestAccounts.create(r, "ana", hash); fail() } catch (e: GuestAccounts.SetupException) {
            assertTrue(e.message!!.contains("uid 1000 already belongs to 'pepe'"))
            assertFalse(e.message!!.contains(hash))
        }
 // solo Debian; el renombrado del usuario «ubuntu» de la imagen de Ubuntu ya no aplica.
    }

    private fun installedDebian(files: File): File {
        val d = File(files, "linux/distros/debian").apply { mkdirs() }
        File(d, "installed").writeText("1\n")
        val r = File(d, "rootfs")
        val src = rootfs()
        src.copyRecursively(r)
        File(files, "linux/active").writeText("debian\n")
        return r
    }

 /** En frío (sin `linux` previo): el proveedor es FullLinux y la orden no da el stub. */
    @Test fun attachEnFrio() {
        FullLinux.detachForTest()
        assertSame(NoLinuxProvider, AppDependencies.linuxProvider)
        val files = tmp.newFolder("files"); val cache = tmp.newFolder("cache")
        FullLinux.attachDirs(files, cache)
        FullLinux.attachDirs(files, cache) // idempotente
        assertSame(FullLinux, AppDependencies.linuxProvider)
        assertTrue(AppDependencies.linuxProvider.available())
        val s = AppDependencies.linuxProvider.runInShell("apt update")
        assertNull(s) // no instalado: sin sesión, pero tampoco excepción
        val msg = LinuxErrors.noSession(null, AppDependencies.linuxProvider.available(), false)
        assertFalse(msg.contains("not available"))
        assertTrue(msg.contains("linux install debian"))
    }

 /** Tras aceptar: el asistente no se reabre (needsFirstBootPassword false) y el nombre es el elegido. */
    @Test fun altaConNombreElegidoSinBucle() {
        val files = tmp.newFolder("files"); val cache = tmp.newFolder("cache")
        val r = installedDebian(files)
        FullLinux.attachDirs(files, cache)
        assertTrue(FullLinux.needsFirstBootPassword)
        val pw = "s3creto!".toCharArray()
        assertTrue(FullLinux.setFirstBootPassword("ana", pw))
        assertNull(FullLinux.lastSetupError)
        assertFalse(FullLinux.needsFirstBootPassword)
        val dir = File(files, "linux/distros/debian")
        assertEquals("ana", LinuxUser.read(dir))
        assertTrue(LinuxUser.packagesPending(dir))
        val shadow = File(r, "etc/shadow").readText()
        assertTrue(shadow.contains("ana:\$6\$"))
        assertFalse(shadow.contains("s3creto"))
        assertFalse(File(files, "linux").walkTopDown().filter { it.isFile }.any { it.readText().contains("s3creto") && it.name != "shadow" })
    }

    @Test fun altaFallidaDejaErrorSinSecretos() {
        val files = tmp.newFolder("files"); val cache = tmp.newFolder("cache")
        val r = installedDebian(files)
        File(r, "etc/passwd").appendText("pepe:x:1000:1000::/home/pepe:/bin/bash\n")
        FullLinux.attachDirs(files, cache)
        assertFalse(FullLinux.setFirstBootPassword("ana", "s3creto!".toCharArray()))
        val e = FullLinux.lastSetupError!!
        assertTrue(e, e.contains("SetupException") && e.contains("uid 1000"))
        assertFalse(e.contains("s3creto") || e.contains("\$6\$"))
        assertTrue(FullLinux.needsFirstBootPassword)
        assertFalse(FullLinux.setFirstBootPassword("root", "x".toCharArray()))
        assertNotNull(FullLinux.lastSetupError)
    }

    @Test fun pasadaDePaquetesConCualquierCodigoEnPantalla() {
        assertTrue(LinuxDiagnostics.packagesMessage("ana", "Debian", 0, 1, "").contains("ready"))
        val m = LinuxDiagnostics.packagesMessage("ana", "Debian", 100, 120_000, "E: Sub-process /usr/bin/dpkg returned an error code (1)\n")
        assertTrue(m.contains("exit code 100") && m.contains("dpkg returned") && m.contains("was created"))
    }

    companion object {
        const val ROOT_PW = "root:x:0:0:root:/root:/bin/bash\ndaemon:x:1:1:daemon:/usr/sbin:/usr/sbin/nologin\n"
        const val GROUP = "root:x:0:\nsudo:x:27:\nusers:x:100:\n"
        const val SHADOW = "root:*:19000:0:99999:7:::\ndaemon:*:19000:0:99999:7:::\n"
    }
}
