/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import android.content.Context
import org.nivoshell.penguinshell.api.DeviceLockResult
import org.nivoshell.penguinshell.api.LinuxEvent
import org.nivoshell.penguinshell.api.PasswdFlow
import org.nivoshell.penguinshell.core.CommandResult
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Collections

/**
 * `linux passwd`. Proot sustituido por un `sh` de pruebas que hace de chpasswd
 * (lee stdin y escribe el shadow que le diga el test); lo real con proot + rootfs Debian está en
 * [PasswdRealProotTest].
 */
@OptIn(DelicateCoroutinesApi::class)
class R7PasswdTest {
    @get:Rule val tmp = TemporaryFolder()

    @After fun cold() { ProotGate.resetForTest(); FullLinux.detachForTest() }

    private val old = "vieja-123"
    private val oldHash = Sha512Crypt.hash(old.toByteArray(), "oldsaltoldsalt12")
    private val rootLine = "root:!:20000:0:99999:7:::"
    private val sudoers = "Defaults env_reset\nroot ALL=(ALL:ALL) ALL\n@includedir /etc/sudoers.d\n"
    private val sudoersD = "ana ALL=(ALL:ALL) ALL\n"

    private fun shadow(userHash: String, root: String = rootLine) =
        "$root\ndaemon:*:20000:0:99999:7:::\nana:$userHash:20000:0:99999:7:::\nbin:*:20000:0:99999:7:::\n"

    private val rootfs: File by lazy {
        File(tmp.root, "rootfs").also { r ->
            File(r, "etc/sudoers.d").mkdirs(); File(r, "usr/sbin").mkdirs()
            File(r, "etc/passwd").writeText("root:x:0:0:root:/root:/bin/bash\nana:x:1000:1000::/home/ana:/bin/bash\n")
            File(r, "etc/shadow").writeText(shadow(oldHash))
            File(r, "etc/sudoers").writeText(sudoers)
            File(r, "etc/sudoers.d/90-tl-user").writeText(sudoersD)
            File(r, "usr/sbin/chpasswd").writeText("#!/bin/sh\n")
        }
    }
    private val work: File by lazy { File(tmp.root, "work").apply { mkdirs() } } // fuera del rootfs: capturas del chpasswd falso

    private val notices: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val scripts: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val logs: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private var running = false
    private var changed = 0

    private fun shadowFile() = File(rootfs, "etc/shadow")
    private fun shadowText() = shadowFile().readText()
    private fun fixtureBytes() = listOf("etc/sudoers", "etc/sudoers.d/90-tl-user", "etc/passwd").map { File(rootfs, it).readBytes().toList() }

 /** Chpasswd falso: guarda stdin y entorno, y deja en `etc/shadow` lo que pida el test. */
    private fun fake(shadowAfter: String?, exit: Int = 0, extra: String = ""): (String) -> ProotCommand.Spec = { script ->
        scripts += script
        val t = work.absolutePath
        if (shadowAfter != null) File(work, "new.shadow").writeText(shadowAfter)
        val body = "cat > '$t/stdin.bin'; env > '$t/env.txt'; echo \"\$0 \$*\" > '$t/argv.txt'; $extra" +
            (if (shadowAfter != null) "cp '$t/new.shadow' '${rootfs.absolutePath}/etc/shadow'; " else "") + "exit $exit"
        ProotCommand.Spec("/bin/sh", listOf("/bin/sh", "-c", body, "fake-chpasswd"), listOf("PATH=/usr/bin:/bin", "HOME=/nonexistent"), "/")
    }

    private fun target(spec: (String) -> ProotCommand.Spec, user: String? = "ana", stopped: () -> Boolean = { !running }) = PasswdService.Target(
        rootfs = rootfs, user = user, specFor = spec, linuxStopped = stopped, log = { logs += it }, afterChange = { changed++ })

    private fun service(idle: Long = 60_000, workMs: Long = 20_000, sync: Boolean = true) = PasswdService(
        notice = { notices += it }, idleTimeoutMs = idle, workTimeoutMs = workMs,
        async = if (sync) { r -> r.run() } else { r -> Thread(r).apply { isDaemon = true }.start() })

    private fun PasswdService.toAsk(t: PasswdService.Target) {
        assertNull(start(t))
        assertEquals(PasswdFlow.ConfirmDeviceLock, flow.value)
        onDeviceLockResult(DeviceLockResult.CONFIRMED)
        assertEquals(PasswdFlow.AskNewPassword, flow.value)
    }

    private fun stdinOf(pw: String) = "ana:$pw\n".toByteArray(Charsets.UTF_8)

    private fun expectedShadowFor(pw: String, salt: String = "newsaltnewsalt12") =
        shadow(Sha512Crypt.hash(pw.toByteArray(Charsets.UTF_8), salt))

 // ------------------------------------------------------------------ rechazos previos

    @Test fun conLinuxArrancadoSeRechazaSinTocarNada() {
        running = true
        val s = service()
        val msg = s.start(target(fake(null)))!!
        assertTrue(msg, msg.contains("Linux está en marcha") && msg.contains("exit"))
        assertEquals(PasswdFlow.Idle, s.flow.value)
        assertFalse(s.isActive)
        assertFalse(ProotGate.isHeld(rootfs))
        assertEquals(shadow(oldHash), shadowText())
 // Y en cuanto para, sí.
        running = false
        assertNull(s.start(target(fake(null))))
        s.cancel()
    }

    @Test fun conElGateOcupadoSeRechazaYNoSeSueltaElAjeno() {
        val other = Any()
        assertTrue(ProotGate.tryAcquire(rootfs, other))
        val s = service()
        val msg = s.start(target(fake(null)))!!
        assertTrue(msg, msg.contains("todavía se está cerrando"))
        assertTrue(ProotGate.isHeld(rootfs))   // el del otro sigue
        assertEquals(PasswdFlow.Idle, s.flow.value)
        ProotGate.release(rootfs, other)
        assertNull(s.start(target(fake(null))))
        s.cancel()
    }

    @Test fun usuarioQueNoSirveSeRechazaConMotivo() {
        val s = service()
        assertTrue(s.start(target(fake(null), user = null))!!.contains("todavía no tiene usuario"))
        assertTrue(s.start(target(fake(null), user = "Root;rm"))!!.contains("todavía no tiene usuario"))
        assertTrue(s.start(target(fake(null), user = "bob"))!!.contains("no existe"))
        File(rootfs, "etc/passwd").appendText("eve:x:1001:1001::/home/eve:/bin/bash\n")
        assertTrue(s.start(target(fake(null), user = "eve"))!!.contains("no existe")) // no es el uid 1000
        File(rootfs, "etc/shadow").writeText("root:!:1:0:99999:7:::\n")
        assertTrue(s.start(target(fake(null)))!!.contains("no aparece en /etc/shadow"))
        assertFalse(ProotGate.isHeld(rootfs))
        assertEquals(PasswdFlow.Idle, s.flow.value)
    }

    @Test fun sinChpasswdErrorClaroYSinGateColgado() {
        File(rootfs, "usr/sbin/chpasswd").delete()
        val s = service()
        val msg = s.start(target(fake(null)))!!
        assertTrue(msg, msg.contains("no tiene 'chpasswd'"))
        assertFalse(ProotGate.isHeld(rootfs))
 // Un enlace (aunque apunte a un fichero real) no vale: sin seguir enlaces.
        File(work, "real-chpasswd").writeText("x")
        java.nio.file.Files.createSymbolicLink(File(rootfs, "usr/sbin/chpasswd").toPath(), File(work, "real-chpasswd").toPath())
        assertTrue(s.start(target(fake(null)))!!.contains("no tiene 'chpasswd'"))
    }

    @Test fun shadowEnlaceSimbolicoNoSeLee() {
        val real = File(work, "real-shadow").apply { writeText(shadow(oldHash)) }
        shadowFile().delete()
        java.nio.file.Files.createSymbolicLink(shadowFile().toPath(), real.toPath())
        val msg = service().start(target(fake(null)))!!
        assertTrue(msg, msg.contains("no se puede leer /etc/shadow de forma segura"))
        assertFalse(ProotGate.isHeld(rootfs))
    }

 // ------------------------------------------------------------------ bloqueo del dispositivo

    @Test fun sinBloqueoSeguroSeRechazaYNoSePideNada() {
        val s = service()
        assertNull(s.start(target(fake(shadow("x")))))
        assertTrue(ProotGate.isHeld(rootfs))    // el gate se toma al empezar y dura toda la operación
        assertTrue(s.isActive)
 // Antes del bloqueo no se acepta ninguna contraseña.
        val a = "Clave-secreta-1".toCharArray(); val b = a.copyOf()
        assertTrue(s.onNewPassword(a, b)!!.contains("no se esperaba"))
        assertTrue(a.all { it == '\u0000' } && b.all { it == '\u0000' })
        s.onDeviceLockResult(DeviceLockResult.NO_SECURE_LOCK)
        val f = s.flow.value as PasswdFlow.Failed
        assertTrue(f.message, f.message.contains("bloqueo de pantalla"))
        assertFalse(ProotGate.isHeld(rootfs))
        assertFalse(s.isActive)
        assertEquals(listOf(f.message), notices.toList())
        assertEquals(shadow(oldHash), shadowText())
        assertTrue(scripts.isEmpty())           // proot ni se construyó
 // Después tampoco se acepta nada.
        assertNotNull(s.onNewPassword("Clave-secreta-1".toCharArray(), "Clave-secreta-1".toCharArray()))
    }

    @Test fun bloqueoCanceladoNoCambiaNada() {
        val s = service()
        assertNull(s.start(target(fake(shadow("x")))))
        s.onDeviceLockResult(DeviceLockResult.CANCELLED)
        assertTrue((s.flow.value as PasswdFlow.Failed).message.contains("cancelado"))
        assertFalse(ProotGate.isHeld(rootfs))
        assertEquals(shadow(oldHash), shadowText())
        assertTrue(scripts.isEmpty())
    }

    @Test fun cancelarEnCualquierPasoSueltaElGate() {
        val s = service()
        assertNull(s.start(target(fake(null))))
        s.cancel()
        assertTrue(s.flow.value is PasswdFlow.Failed)
        assertFalse(ProotGate.isHeld(rootfs))
        s.cancel()                              // acusa recibo
        assertEquals(PasswdFlow.Idle, s.flow.value)
        s.toAsk(target(fake(null)))
        s.cancel()
        assertTrue(s.flow.value is PasswdFlow.Failed)
        assertFalse(ProotGate.isHeld(rootfs))
        assertEquals(shadow(oldHash), shadowText())
    }

    @Test fun siLaUiSeOlvidaElVigilanteLibera() {
        val s = service(idle = 250)
        assertNull(s.start(target(fake(null))))
        val end = System.currentTimeMillis() + 5_000
        while (s.isActive && System.currentTimeMillis() < end) Thread.sleep(20)
        assertTrue((s.flow.value as PasswdFlow.Failed).message.contains("se agotó el tiempo"))
        assertFalse(ProotGate.isHeld(rootfs))
        assertEquals(shadow(oldHash), shadowText())
 // Y tras la contraseña, mientras aplica, el vigilante ya no actúa (ver prueba del tiempo límite).
    }

    @Test fun noSePuedeEmpezarDosVeces() {
        val s = service()
        s.toAsk(target(fake(null)))
        assertTrue(s.start(target(fake(null)))!!.contains("ya hay un cambio en marcha"))
        assertTrue(ProotGate.isHeld(rootfs))
        s.cancel()
    }

 // ------------------------------------------------------------------ contraseña rechazada

    @Test fun contrasenasRechazadasSeQuedanEnElPasoYSeBorran() {
        val s = service()
        s.toAsk(target(fake(expectedShadowFor("Valida-1"))))
        val secret = "Secreto-Único-77"
        fun tryIt(pw: String, conf: String, expect: String) {
            val a = pw.toCharArray(); val b = conf.toCharArray()
            val msg = s.onNewPassword(a, b)
            assertNotNull("«${pw.replace("\n", "\\n")}»", msg)
            assertTrue("$msg / $expect", msg!!.contains(expect))
            assertFalse(msg.contains(secret))
            assertTrue("a borrado", a.all { it == '\u0000' }); assertTrue("b borrado", b.all { it == '\u0000' })
            assertEquals(PasswdFlow.AskNewPassword, s.flow.value)
            assertTrue(ProotGate.isHeld(rootfs))
        }
        tryIt(secret, secret + "x", "no coinciden")
        tryIt(secret, secret.uppercase(), "no coinciden")
        tryIt(secret, secret + " ", "no coinciden")           // un espacio final cuenta: no se recorta
        tryIt("", "", "vacía")
        tryIt("$secret\n", "$secret\n", "control")
        tryIt("$secret\r", "$secret\r", "control")
        tryIt("a\r\nb$secret", "a\r\nb$secret", "control")
        tryIt("a\tb$secret", "a\tb$secret", "control")
        tryIt("a\u0000b$secret", "a\u0000b$secret", "control")
        tryIt("a\u007f$secret", "a\u007f$secret", "control")
        tryIt("a\u0085$secret", "a\u0085$secret", "control")
        tryIt("x".repeat(300), "x".repeat(300), "demasiado larga")
        tryIt("lone\ud83d$secret", "lone\ud83d$secret", "carácter no válido")
        assertTrue(scripts.isEmpty())                          // nada llegó al proot
        assertEquals(shadow(oldHash), shadowText())
 // Y la buena sigue funcionando después de tantos fallos.
        assertNull(s.onNewPassword("Valida-1".toCharArray(), "Valida-1".toCharArray()))
        assertEquals(PasswdFlow.Done, s.flow.value)
    }

 // ------------------------------------------------------------------ bytes idénticos

    @Test fun bytesIdenticosEntreRecibidoStdinYVerificacionDeCrypt() {
        val cases = listOf(
            "  con espacios  ", "Mayúscula-Inicial", "ñandú ÉÜ", "emoji😀fin", "a:b:c d", "último ", " primero", "e\u0301n",
            "x".repeat(256), "ÿ", "\u00a0nbsp\u00a0", "日本語-пароль-🔑",
        )
        for (pw in cases) {
            ProotGate.resetForTest(); notices.clear(); scripts.clear(); logs.clear()
            File(work, "stdin.bin").delete()
            File(rootfs, "etc/shadow").writeText(shadow(oldHash))
            val expected = expectedShadowFor(pw)
            val s = service()
            s.toAsk(target(fake(expected)))
            val a = pw.toCharArray(); val b = pw.toCharArray()
            assertNull(pw, s.onNewPassword(a, b))
            assertEquals(pw, PasswdFlow.Done, s.flow.value)
 // 1) lo que llegó al stdin del proceso: usuario, «:», los bytes UTF-8 exactos y «\n».
            assertArrayEquals(pw, stdinOf(pw), File(work, "stdin.bin").readBytes())
 // 2) lo que verifica crypt: el hash del shadow nuevo es el de esos mismos bytes…
            val hash = shadowText().lines().first { it.startsWith("ana:") }.split(':')[1]
            assertTrue(pw, Sha512Crypt.verify(pw.toByteArray(Charsets.UTF_8), hash))
 // …y no el de la variante recortada, normalizada o con salto (aunque se parezca).
            assertFalse(Sha512Crypt.verify((pw + "\n").toByteArray(Charsets.UTF_8), hash))
            if (pw != pw.trim()) assertFalse(pw, Sha512Crypt.verify(pw.trim().toByteArray(Charsets.UTF_8), hash))
            assertFalse(Sha512Crypt.verify(old.toByteArray(), hash))
 // 3) recibido: se borró.
            assertTrue(a.all { it == '\u0000' } && b.all { it == '\u0000' })
            assertEquals(listOf("Contraseña cambiada."), notices.toList())
            assertEquals(1, changed.also { changed = 0 })
            assertFalse(ProotGate.isHeld(rootfs))
        }
    }

    @Test fun elServicioBorraLosBytesUtf8() {
        var seen: ByteArray? = null
        var during: List<Byte>? = null
        val s = PasswdService(notice = { }, applier = { _, pw -> seen = pw; during = pw.toList(); PasswdChange.Outcome.Ok }, async = { it.run() })
        s.toAsk(target(fake(null)))
        assertNull(s.onNewPassword("Ñu 😀 ".toCharArray(), "Ñu 😀 ".toCharArray()))
        assertEquals("Ñu 😀 ".toByteArray(Charsets.UTF_8).toList(), during)
        assertTrue(seen!!.all { it == 0.toByte() })
        assertEquals(PasswdFlow.Done, s.flow.value)
        assertFalse(ProotGate.isHeld(rootfs))
 // Un fallo inesperado del aplicador también borra y suelta el gate.
        val s2 = PasswdService(notice = { }, applier = { _, pw -> seen = pw; throw IllegalStateException("boom Secreto") }, async = { it.run() })
        s2.toAsk(target(fake(null)))
        assertNull(s2.onNewPassword("Clave-1".toCharArray(), "Clave-1".toCharArray()))
        assertTrue(seen!!.all { it == 0.toByte() })
        val f = s2.flow.value as PasswdFlow.Failed
        assertFalse(f.message.contains("Secreto")); assertFalse(f.message.contains("boom"))
        assertFalse(ProotGate.isHeld(rootfs))
    }

 // ------------------------------------------------------------------ root, sudoers, verificación, fallos

    @Test fun rootYSudoersNoCambianEnElCaminoFeliz() {
        val before = fixtureBytes()
        val s = service()
        s.toAsk(target(fake(expectedShadowFor("Nueva-clave-9"))))
        assertNull(s.onNewPassword("Nueva-clave-9".toCharArray(), "Nueva-clave-9".toCharArray()))
        assertEquals(PasswdFlow.Done, s.flow.value)
        val lines = shadowText().lines()
        assertEquals(rootLine, lines.first { it.startsWith("root:") })             // root sigue bloqueado
        assertTrue(lines.first { it.startsWith("daemon:") }.contains(":*:"))
        assertEquals(before, fixtureBytes())                                         // sudoers, 90-tl-user y passwd intactos
        assertFalse(File(rootfs, "etc/sudoers.d/90-tl-user").readText().contains("NOPASSWD"))
        assertFalse(File(rootfs, "etc/sudoers").readText().contains("NOPASSWD"))
        assertEquals(1, changed)
    }

    @Test fun noBastaConQueElHashCambie() {
        val before = shadow(oldHash)
 // chpasswd «sale con 0» y cambia el hash, pero al de OTRA contraseña (aquí, sin el espacio final):
 // no es Done y el shadow se restaura byte a byte.
        val s = service()
        s.toAsk(target(fake(expectedShadowFor("Clave 1"), 0)))
        assertNull(s.onNewPassword("Clave 1 ".toCharArray(), "Clave 1 ".toCharArray()))
        val f = s.flow.value as PasswdFlow.Failed
        assertTrue(f.message, f.message.contains("no se pudo comprobar") && f.message.contains("se conserva la anterior"))
        assertNotEquals(before, expectedShadowFor("Clave 1"))
        assertEquals(before, shadowText())
        assertEquals("rw-------", java.nio.file.attribute.PosixFilePermissions.toString(
            java.nio.file.Files.getPosixFilePermissions(shadowFile().toPath())))
        assertFalse(ProotGate.isHeld(rootfs))
        assertEquals(0, changed)
        assertEquals(listOf(f.message), notices.toList())
 // Con los bytes exactos (espacio final incluido) sí es Done.
        val s2 = service()
        s2.toAsk(target(fake(expectedShadowFor("Clave 1 "), 0)))
        assertNull(s2.onNewPassword("Clave 1 ".toCharArray(), "Clave 1 ".toCharArray()))
        assertEquals(PasswdFlow.Done, s2.flow.value)
        assertEquals(1, changed)
    }

    @Test fun sinCambioNoEsHecho() {
        val s = service()
        s.toAsk(target(fake(null, 0)))                               // sale con 0 y no toca nada
        assertNull(s.onNewPassword("Algo-123".toCharArray(), "Algo-123".toCharArray()))
        assertTrue((s.flow.value as PasswdFlow.Failed).message.contains("no se pudo comprobar"))
        assertEquals(shadow(oldHash), shadowText())
        assertEquals(0, changed)
    }

    @Test fun siTocaAOtrasLineasSeRestauraAunqueLaDelUsuarioSeaBuena() {
        val pw = "Buena-clave-5"
        val sh = shadow(Sha512Crypt.hash(pw.toByteArray(), "saltsaltsalt1234"), root = "root:\$6\$abc\$def:20000:0:99999:7:::")
        val s = service()
        s.toAsk(target(fake(sh, 0)))
        assertNull(s.onNewPassword(pw.toCharArray(), pw.toCharArray()))
        assertTrue(s.flow.value is PasswdFlow.Failed)
        assertEquals(shadow(oldHash), shadowText())                  // root vuelve a «!»
        assertEquals(0, changed)
    }

    @Test fun codigosDeSalidaDeChpasswd() {
        data class C(val code: Int, val has: String)
        for (c in listOf(C(1, "-c SHA512"), C(10, "no pudo actualizar"), C(127, "código de salida 127"), C(2, "código de salida 2"))) {
            ProotGate.resetForTest(); notices.clear()
 // chpasswd falso que además deja el shadow a medias: se restaura siempre.
            val s = service()
            s.toAsk(target(fake(shadow("\$6\$partial\$zzz"), c.code)))
            assertNull(s.onNewPassword("Nada-1234".toCharArray(), "Nada-1234".toCharArray()))
            val f = s.flow.value as PasswdFlow.Failed
            assertTrue("${c.code}: ${f.message}", f.message.contains(c.has) && f.message.contains("no ha cambiado"))
            assertEquals(shadow(oldHash), shadowText())
            assertFalse(ProotGate.isHeld(rootfs))
            assertFalse(f.message.contains("Nada-1234"))
            File(rootfs, "etc/shadow").writeText(shadow(oldHash))
        }
        assertEquals(0, changed)
    }

    @Test fun tiempoLimiteMataElArbolYLiberaElGate() {
        val s = service(workMs = 800, sync = false)
        s.toAsk(target(fake(shadow("\$6\$late\$x"), 0, extra = "sleep 120 & echo \$! > '${work.absolutePath}/child.pid'; echo \$\$ > '${work.absolutePath}/sh.pid'; wait; ")))
        val t0 = System.currentTimeMillis()
        assertNull(s.onNewPassword("Lenta-clave-1".toCharArray(), "Lenta-clave-1".toCharArray()))
        assertEquals(PasswdFlow.Running, s.flow.value)
        assertTrue(ProotGate.isHeld(rootfs))                          // durante la operación
        val end = t0 + 20_000
        while (s.flow.value is PasswdFlow.Running && System.currentTimeMillis() < end) Thread.sleep(20)
        val f = s.flow.value as PasswdFlow.Failed
        assertTrue(f.message, f.message.contains("se agotó el tiempo tras 60 s") || f.message.contains("se agotó el tiempo"))
        assertTrue("tardó ${System.currentTimeMillis() - t0} ms", System.currentTimeMillis() - t0 < 15_000)
        assertFalse(ProotGate.isHeld(rootfs))
 // Nadie sigue vivo: ni el `sh` ni el `sleep` hijo.
        for (n in listOf("sh.pid", "child.pid")) {
            val pid = File(work, n).readText().trim().toInt()
            var alive = true
            val limit = System.currentTimeMillis() + 5_000
            while (alive && System.currentTimeMillis() < limit) {
                alive = File("/proc/$pid").exists() && !File("/proc/$pid/stat").readText().substringAfter(") ").startsWith("Z")
                if (alive) Thread.sleep(50)
            }
            assertFalse("$n sigue vivo", alive)
        }
        assertEquals(shadow(oldHash), shadowText())                   // lo que dejó a medias se restauró
        assertEquals(listOf(f.message), notices.toList())
 // Y se puede volver a intentar.
        ProotGate.resetForTest()
        assertNull(service().start(target(fake(null))))
    }

 // ------------------------------------------------------------------ la contraseña no sale de stdin

    @Test fun laContrasenaSoloVaPorStdinYNuncaAParaElResto() {
        val pw = "Sec-Único-ñ😀-9Q"
        val expected = expectedShadowFor(pw)
        val s = service()
 // proot de verdad (ProotCommand.build) con el script que pide el servicio: ni argv ni env lo llevan.
        val real = fun(script: String): ProotCommand.Spec {
            scripts += script
            return ProotCommand.build(File("/nonexistent/lib"), rootfs, File(tmp.root, "proot-tmp"), user = null, script = script)
        }
        var captured: ProotCommand.Spec? = null
        s.toAsk(target({ sc -> real(sc).also { captured = it }; fake(expected)(sc) }))
        assertNull(s.onNewPassword(pw.toCharArray(), pw.toCharArray()))
        assertEquals(PasswdFlow.Done, s.flow.value)
        assertEquals(listOf("chpasswd -c SHA512", "chpasswd -c SHA512"), scripts.toList())   // orden fija
        val spec = captured!!
        assertTrue(spec.argv.contains("-0"))                          // root falso, como ExtrasProcess
        assertFalse(spec.argv.any { it.contains(pw) || it.contains("Sec-") } || spec.env.any { it.contains(pw) || it.contains("Sec-") })
        assertEquals("/bin/sh", spec.argv[spec.argv.size - 3]); assertEquals("-c", spec.argv[spec.argv.size - 2])
        assertEquals("chpasswd -c SHA512", spec.argv.last())
 // Lo que vio el proceso (argv y entorno reales) tampoco.
        for (n in listOf("argv.txt", "env.txt")) assertFalse(n, File(work, n).readText().contains("Sec-"))
        assertTrue(File(work, "stdin.bin").readBytes().contentEquals(stdinOf(pw)))
 // Log, avisos y estados: nada.
        val all = (logs + notices + listOf(s.flow.value.toString())).joinToString("\n")
        assertFalse(all.contains("Sec-")); assertFalse(all.contains("Único")); assertFalse(all.contains(pw))
        assertTrue(logs.joinToString().contains("exit code: 0"))
    }

 // ------------------------------------------------------------------ extremo a extremo con FullLinux y la orden

    private class Backend(var start: () -> String?, var active: Boolean = false) : LinuxCommand.Backend {
        override val isInstalled = true
        override var isBusy = false
        override val passwdActive: Boolean get() = active
        override fun attach(context: Context) {}
        override fun prepare(mode: LinuxCommand.Mode) {}
        override fun remove() {}
        override fun startPasswd() = start()
    }

    private fun CommandResult.text() = lines.joinToString("\n") { it.text }

    @Test fun laOrdenDelLauncher() {
        val be = Backend({ null })
        val c = LinuxCommand(be)
        val ok = c.handle(listOf("passwd"))
        assertEquals(0, ok.exitCode)
        assertTrue(ok.text(), ok.text().contains("bloqueo de pantalla"))
        assertEquals(0, c.handle(listOf("PASSWD")).exitCode)
        be.start = { "linux passwd: Linux está en marcha. Escribe 'exit' para pararlo y después 'linux passwd'." }
        val no = c.handle(listOf("passwd"))
        assertEquals(1, no.exitCode)
        assertTrue(no.text(), no.text().contains("Escribe 'exit'"))
        assertEquals(1, c.handle(listOf("passwd", "extra")).exitCode)               // uso
 // Mientras dura, las demás órdenes dicen por qué no.
        be.active = true
        assertTrue(c.handle(emptyList()).text().contains("hay un cambio de contraseña en marcha"))
        assertTrue(c.handle(listOf("reset")).text().contains("hay un cambio de contraseña en marcha"))
        assertTrue(c.handle(listOf("log")).exitCode == 0)
        assertTrue(c.usage.contains("passwd"))
        assertTrue(c.manual.contains("linux passwd"))
 // Un Backend sin soporte (play, tests viejos) responde claro.
        val none = object : LinuxCommand.Backend {
            override val isInstalled = true; override val isBusy = false
            override fun attach(context: Context) {}; override fun prepare(mode: LinuxCommand.Mode) {}; override fun remove() {}
        }
        assertTrue(LinuxCommand(none).handle(listOf("passwd")).text().contains("no disponible"))
    }

    private fun installedFullLinux(): File {
        val files = File(tmp.root, "app-files").apply { mkdirs() }
        FullLinux.attachDirs(files, File(tmp.root, "app-cache").apply { mkdirs() })
        val inst = FullLinux.javaClass.getDeclaredField("installer").apply { isAccessible = true }.get(FullLinux) as RootfsInstaller
 // El rootfs de pruebas pasa a ser el de la distro activa.
        inst.rootfs.parentFile.mkdirs()
        rootfs.copyRecursively(inst.rootfs, overwrite = true)
        File(inst.distroDir, "installed").writeText("ok")
        LinuxUser.write(inst.distroDir, "ana")
        return inst.rootfs
    }

    @Test fun deExtremoAExtremoConFullLinux() {
        val r = installedFullLinux()
        val shadowR = File(r, "etc/shadow")
        val pw = "Fin-a-fin-Ñ😀 7"
        val newShadow = shadow(Sha512Crypt.hash(pw.toByteArray(Charsets.UTF_8), "e2esalte2esalt12"))
        FullLinux.passwdSpecOverride = { script ->
            scripts += script
            File(work, "new.shadow").writeText(newShadow)
            val body = "cat > '${work.absolutePath}/stdin.bin'; cp '${work.absolutePath}/new.shadow' '${shadowR.absolutePath}'"
            ProotCommand.Spec("/bin/sh", listOf("/bin/sh", "-c", body), listOf("PATH=/usr/bin:/bin"), "/")
        }
        val events = Collections.synchronizedList(mutableListOf<LinuxEvent>())
        GlobalScope.launch(Dispatchers.Unconfined) { FullLinux.events.collect { events += it } }
        val cmd = LinuxCommand(FullLinux)
        assertEquals(0, cmd.handle(listOf("passwd")).exitCode)
        assertEquals(PasswdFlow.ConfirmDeviceLock, FullLinux.passwdFlow.value)
        assertTrue(FullLinux.isBusy)
        assertTrue(FullLinux.passwdActive)
        assertTrue(ProotGate.isHeld(r))
 // Mientras dura, abrir Linux no arranca nada y lo dice.
        assertTrue(cmd.handle(emptyList()).text().contains("hay un cambio de contraseña en marcha"))
        FullLinux.onDeviceLockResult(true)
        assertEquals(PasswdFlow.AskNewPassword, FullLinux.passwdFlow.value)
 // Dos contraseñas distintas: error y seguimos.
        assertNotNull(FullLinux.onNewPassword(pw.toCharArray(), (pw + "x").toCharArray()))
        assertNull(FullLinux.onNewPassword(pw.toCharArray(), pw.toCharArray()))
        val end = System.currentTimeMillis() + 20_000
        while (FullLinux.passwdFlow.value is PasswdFlow.Running && System.currentTimeMillis() < end) Thread.sleep(20)
        assertEquals(PasswdFlow.Done, FullLinux.passwdFlow.value)
        assertFalse(ProotGate.isHeld(r))
        assertFalse(FullLinux.isBusy)
        assertArrayEquals(stdinOf(pw), File(work, "stdin.bin").readBytes())
        assertEquals("Contraseña cambiada.", (events.single { it is LinuxEvent.Notice } as LinuxEvent.Notice).text)
 // La contraseña no está en NINGÚN fichero de la app (log, prefs, marcas…); el shadow lleva el hash.
        val needle = pw.toByteArray(Charsets.UTF_8)
        val hits = File(tmp.root, "app-files").walkTopDown().filter { it.isFile }.filter { f ->
            val b = f.readBytes(); (0..b.size - needle.size).any { i -> needle.indices.all { b[i + it] == needle[it] } }
        }.map { it.path }.toList()
        assertEquals(emptyList<String>(), hits)
        assertTrue(File(tmp.root, "app-files").walkTopDown().none { it.name.endsWith(".tl-new") })
 // Una segunda orden con la anterior ya terminada vuelve a empezar y se puede cancelar.
        assertNull(FullLinux.startPasswd())
        assertTrue(FullLinux.startPasswd()!!.contains("ya hay un cambio en marcha"))
        FullLinux.cancelPasswd()
        assertFalse(ProotGate.isHeld(r))
        assertTrue(shadowR.readText().lines().first { it.startsWith("root:") } == rootLine)
    }

    @Test fun elAltaTambienRechazaControlYVacia() {
        for (bad in listOf("", "a\nb", "a\rb", "a\tb", "a\u0000", "a\u007f", "a\u0085", "a\u009f", "x".repeat(257), "z\ud83d")) {
            assertFalse(bad, LinuxUser.validPassword(bad.toCharArray()))
        }
        for (ok in listOf(" a ", "Ñandú", "😀", "a:b", "x".repeat(256))) assertTrue(ok, LinuxUser.validPassword(ok.toCharArray()))
        val r = installedFullLinux()
        File(r.parentFile, "user").delete()
        val pw = "a\nSecretoÚnico".toCharArray()
        assertFalse(FullLinux.setFirstBootPassword("ana", pw))
        val e = FullLinux.lastSetupError!!
        assertTrue(e, e.contains("caracteres de control"))
        assertFalse(e.contains("Secreto"))
        assertEquals(oldHash, File(r, "etc/shadow").readLines().first { it.startsWith("ana:") }.split(':')[1])
    }

 // ------------------------------------------------------------------ crypt

    @Test fun verifyReconoceSalYRondasYRechazaBasura() {
        val h = Sha512Crypt.hash("Hello world!".toByteArray(), "saltstring")
        assertTrue(Sha512Crypt.verify("Hello world!".toByteArray(), h))
        assertFalse(Sha512Crypt.verify("Hello world".toByteArray(), h))
        assertFalse(Sha512Crypt.verify("hello world!".toByteArray(), h))
        val r = Sha512Crypt.hash("pw".toByteArray(), "saltsaltsalt", 10000)
        assertTrue(r.startsWith("\$6\$rounds=10000\$"))
        assertTrue(Sha512Crypt.verify("pw".toByteArray(), r))
        assertTrue(Sha512Crypt.verify("pw".toByteArray(), Sha512Crypt.hash("pw".toByteArray(), "s", 5000, true)))
        for (junk in listOf("", "!", "*", "!\$6\$abc\$def", "\$1\$abc\$def", "\$6\$", "\$6\$\$abc", "\$6\$rounds=abc\$salt\$x", "\$6\$rounds=5\$salt\$x",
            "\$6\$rounds=999999999\$salt\$x", "\$6\$rounds=10000", "\$6\$sal t\$x", "\$6\$" + "a".repeat(17) + "\$x", h + "x", h.dropLast(1))) {
            assertFalse(junk, Sha512Crypt.verify("pw".toByteArray(), junk))
        }
    }

    @Test fun elTextoDeUsoYElPlanCoinciden() {
        assertEquals("linux [install|setup [profile]|reset|remove|log|red [on|off]|passwd|limits]", LinuxCommand(Backend({ null })).usage)
        assertEquals("chpasswd -c SHA512", ShellScripts.PASSWD_SCRIPT)
    }
}
