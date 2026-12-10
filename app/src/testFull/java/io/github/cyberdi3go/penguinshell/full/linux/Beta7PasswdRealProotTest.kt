/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import io.github.cyberdi3go.penguinshell.api.DeviceLockResult
import io.github.cyberdi3go.penguinshell.api.PasswdFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit

/**
 * `linux passwd` con proot x86_64 parcheado + rootfs Debian REALES (los de la caja de
 * pruebas: /tmp/b7/proot-x86 y /tmp/b7/offer/rootfs). Si no están (CI, otro PC), la prueba se salta.
 *
 * El proot de producción (`-0`, sin tty, ProcessBuilder, `chpasswd -c SHA512` por stdin) es el de verdad; la
 * comprobación de `sudo -i` va en una pty real con `native/tests/proot-passwd-sudo-test.py` (la contraseña va por
 * la variable TL_PW de ese proceso de prueba, nunca por el código de producción). No cubre arm64 ni Android.
 */
class R7PasswdRealProotTest {
    @get:Rule val tmp = TemporaryFolder()

    @After fun gate() = ProotGate.resetForTest()

    private val proot = File("/tmp/b7/proot-x86/proot")
    private val loader = File("/tmp/b7/proot-x86/loader")
    private val base = File("/tmp/b7/offer/rootfs")

    private fun script(): File? {
        var d: File? = File(System.getProperty("user.dir")).absoluteFile
        while (d != null) {
            File(d, "native/tests/proot-passwd-sudo-test.py").takeIf { it.isFile }?.let { return it }
            d = d.parentFile
        }
        return null
    }

    private fun run(cmd: List<String>, env: Map<String, String> = emptyMap(), timeoutS: Long = 180): Pair<Int, String> {
        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        pb.environment().putAll(env)
        val p = pb.start()
        val out = p.inputStream.bufferedReader().readText()
        assertTrue("timeout: ${cmd.first()}", p.waitFor(timeoutS, TimeUnit.SECONDS))
        return p.exitValue() to out
    }

    @Test fun sudoIEntraConLaNuevaYFallaConLaAntigua() {
        val py = script()
        assumeTrue("falta proot x86 / rootfs / script", proot.canExecute() && loader.isFile && File(base, "usr/sbin/chpasswd").isFile && py != null)
        assumeTrue("falta python3", runCatching { run(listOf("python3", "--version")).first == 0 }.getOrDefault(false))

        val rootfs = File(tmp.root, "rootfs")
        assertEquals(0, run(listOf("cp", "-a", base.absolutePath, rootfs.absolutePath)).first)
        val bin = File(tmp.root, "bin").apply { mkdirs() }
        Files.copy(proot.toPath(), File(bin, "libproot.so").toPath(), StandardCopyOption.REPLACE_EXISTING)
        Files.copy(loader.toPath(), File(bin, "libproot-loader.so").toPath(), StandardCopyOption.REPLACE_EXISTING)
        File(bin, "libproot.so").setExecutable(true); File(bin, "libproot-loader.so").setExecutable(true)
        val ptmp = File(tmp.root, "proot-tmp").apply { mkdirs() }
        val user = "prueba"

        val old = "Vieja clave 1"
        val new = " Nueva:Ñandú-Éxito😀 "      // espacios al principio y al final, dos puntos, ñ, é, emoji
        val shadowFile = File(rootfs, "etc/shadow")
        val lines = shadowFile.readLines().map { l ->
            if (l.startsWith("$user:")) l.split(':').toMutableList().also { it[1] = Sha512Crypt.hash(old.toByteArray(), "viejasalviejasal") }.joinToString(":") else l
        }
        GuestAccounts.writeAtomic(shadowFile, lines, "rw-------")
        val rootBefore = lines.first { it.startsWith("root:") }
        val fixed = listOf("etc/sudoers", "etc/sudoers.d/90-tl-user", "etc/passwd", "etc/group").map { File(rootfs, it) }.filter { it.isFile }
        val fixedBefore = fixed.map { it.readBytes().toList() }
        assertTrue(File(rootfs, "etc/sudoers.d/90-tl-user").isFile)

        fun sudo(pw: String): Pair<Boolean, String> {
            val (code, out) = run(listOf("python3", py!!.absolutePath, "--proot", proot.absolutePath, "--loader", loader.absolutePath,
                "--rootfs", rootfs.absolutePath, "--tmp", File(tmp.root, "sudo-tmp").absolutePath, "--user", user), mapOf("TL_PW" to pw))
            return (code == 0 && out.contains("RESULT sudo_root=True")) to out
        }
 // Control: antes del cambio entra la vieja y no la nueva (así la prueba demuestra que el arnés discrimina).
        assertTrue(sudo(old).second, sudo(old).first)
        assertFalse(sudo(new).second, sudo(new).first)

 // `linux passwd` completo: estados, gate, proot -0 real, verificación con crypt.
        val logs = mutableListOf<String>(); val notices = mutableListOf<String>()
        val svc = PasswdService(notice = { notices += it }, async = { it.run() })
        val target = PasswdService.Target(rootfs, user,
            specFor = { sc -> ProotCommand.build(bin, rootfs, ptmp, user = null, script = sc) },
            linuxStopped = { true }, log = { logs += it })
        assertNull(svc.start(target))
        assertTrue(ProotGate.isHeld(rootfs))
        svc.onDeviceLockResult(DeviceLockResult.CONFIRMED)
        val a = new.toCharArray(); val b = new.toCharArray()
        assertNull(svc.onNewPassword(a, b))
        assertTrue(a.all { it == '\u0000' } && b.all { it == '\u0000' })
        assertEquals(logs.joinToString("\n"), PasswdFlow.Done, svc.flow.value)
        assertEquals(listOf("Password changed."), notices)
        assertFalse(ProotGate.isHeld(rootfs))

 // El hash del shadow real es el de esos bytes exactos, y solo cambió la línea del usuario.
        val after = shadowFile.readLines()
        val hash = after.first { it.startsWith("$user:") }.split(':')[1]
        assertTrue(hash.startsWith("\$6\$"))
        assertTrue(Sha512Crypt.verify(new.toByteArray(Charsets.UTF_8), hash))
        assertFalse(Sha512Crypt.verify(new.trim().toByteArray(Charsets.UTF_8), hash))
        assertEquals(rootBefore, after.first { it.startsWith("root:") })                        // root sigue bloqueado
        assertEquals(fixedBefore, fixed.map { it.readBytes().toList() })                         // sudoers, 90-tl-user, passwd, group
        assertFalse(File(rootfs, "etc/sudoers.d/90-tl-user").readText().contains("NOPASSWD"))
        assertFalse(logs.joinToString().contains("Nueva") || logs.joinToString().contains("Ñandú"))
        assertTrue(File(rootfs, "etc").listFiles()!!.none { it.name.endsWith(".tl-new") || it.name.endsWith(".lock") })

 // `sudo -i` real: entra con la nueva y falla con la antigua.
        assertTrue(sudo(new).second, sudo(new).first)
        assertFalse(sudo(old).second, sudo(old).first)
    }
}
