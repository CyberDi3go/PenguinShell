/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.api.LinuxEvent
import org.nivoshell.penguinshell.api.LinuxPhase
import org.nivoshell.penguinshell.api.LinuxStopReason
import org.nivoshell.penguinshell.api.PackageInstall
import org.nivoshell.penguinshell.core.HistoryRules
import org.nivoshell.penguinshell.core.HistoryStore
import org.nivoshell.penguinshell.core.Nonce
import org.nivoshell.penguinshell.ui.fake.FakeShellSession
import org.nivoshell.penguinshell.ui.linux.DefaultSessionPredictor
import org.nivoshell.penguinshell.ui.linux.LinuxSessionController
import org.nivoshell.penguinshell.ui.linux.SecretInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.DelicateCoroutinesApi
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.util.Base64
import java.util.Collections
import java.util.concurrent.TimeUnit

/**
 * historial con bash libre / tras sudo, log privado y timeout del proot de
 * la oferta, marca trap EXIT no exportada, bytes de la contraseña del alta = sendSecret, host= en el log.
 */
@OptIn(DelicateCoroutinesApi::class)
class R7QaTest {
    @get:Rule val tmp = TemporaryFolder()

    @After fun gate() = ProotGate.resetForTest()

    private class FakeRaw : RawShell {
        override val pid = 200
        val writes: MutableList<String> = Collections.synchronizedList(mutableListOf())
        var echo: Boolean? = false
        override fun write(text: String) { writes += text }
        override fun writeBytes(bytes: ByteArray) { writes += String(bytes, Charsets.UTF_8) }
        override fun echoEnabled() = echo
        override fun resize(cols: Int, rows: Int) = Unit
        override fun close() = Unit
    }

    private class FakeProbe : ProcProbe {
        override fun userBash(prootPid: Int) = 201
        override fun extraProcesses(known: Set<Int>): Int = 0
        override fun rootShell(userBash: Int): List<Int>? = null
    }

    private val raw = FakeRaw()
    private val events: MutableList<LinuxEvent> = Collections.synchronizedList(mutableListOf())
    private val out: MutableList<String> = Collections.synchronizedList(mutableListOf())

    private fun b64(s: String) = Base64.getEncoder().encodeToString(s.toByteArray())
    private fun bash(): File? = listOf("/bin/bash", "/usr/bin/bash").map(::File).firstOrNull { it.canExecute() }

    private fun controller(): ShellController {
        val c = ShellController(raw, FakeProbe(), LinuxPrefs(File(tmp.root, "prefs")), "user", { "android" }, { true },
            object : ShellController.Listener { override fun onEvent(event: LinuxEvent) { events += event } }, clock = { 1_000_000L })
        GlobalScope.launch(Dispatchers.Unconfined) { c.output.collect { out += it } }
        return c
    }

    private fun startFree(c: ShellController, cwd: String = "/home/user"): String {
        c.start()
        val n = Regex("^ __tl_n=([0-9a-f]{32});").find(raw.writes.first { it.startsWith(" __tl_n=") })!!.groupValues[1]
        c.onRaw(" __tl_n=…\r\n")
        c.onRaw("\u001b]6973;$n;p;0;${b64(cwd)}\u0007")
        assertEquals(LinuxPhase.FREE, c.state.phase)
        return n
    }

    private object NoSink : LinuxSessionController.Sink {
        override fun onOutput(chunk: org.nivoshell.penguinshell.ui.linux.LineChunk) = Unit
        override fun onEnded(lastLine: String?) = Unit
    }

 // ------------------------------------------------------------ historial

 /**
 * Orden normal (`ls -la`) con bash LIBRE (marca nonce válida, termios ECHO apagado por readline)
 * SÍ se guarda en el predictor (vía LinuxSessionController.enter) y en HistoryStore.
 * Tras `sudo -i`, la contraseña tecleada NO se guarda.
 */
    @Test fun lsLaConBashLibreSeGuardaYTrasSudoLaContrasenaNo() {
        val c = controller()
        startFree(c)
        raw.echo = false
        assertEquals(true, c.echoEnabled()) // eco efectivo: FREE por marca, aunque termios esté apagado

        val hist = DefaultSessionPredictor()
        val store = HistoryStore(File(tmp.newFolder(), "history.v1"))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val fake = FakeShellSession()
            val session = LinuxSessionController(
                fake, scope, MutableStateFlow(80 to 24), NoSink, null,
                providerEcho = { c.echoEnabled() }, history = hist,
            )
            session.start()

            session.enter("ls -la")
            assertEquals(listOf("ls -la"), hist.entries)
            assertTrue(HistoryRules.echoAllowsRecording(c.echoEnabled()))
            assertTrue(store.append("ls -la"))
            assertEquals(listOf("ls -la"), store.entries())
            assertEquals(" -la", hist.predict("ls", null))

 // Contrapunto: sudo -i → BUSY / secretRisk, eco efectivo apagado; la contraseña no entra.
            c.write("sudo -i\n")
            assertEquals(LinuxPhase.BUSY, c.state.phase)
            raw.echo = true // aún no ha apagado termios
            assertEquals(false, c.echoEnabled())
            assertFalse(HistoryRules.echoAllowsRecording(c.echoEnabled()))
            val before = hist.entries.toList()
            session.enter(" Hunter2ñ ")
            assertEquals(before, hist.entries)
            assertFalse(hist.entries.any { it.contains("Hunter2") || it.contains("ñ") })
            assertFalse(store.append(" Hunter2ñ ", raw = " Hunter2ñ "))
            assertEquals(listOf("ls -la"), store.entries())
            assertNull(hist.predict(" Hun", null))
        } finally {
            scope.cancel()
        }
    }

 // ------------------------------------------------------------ log de la oferta

    @Test fun logPrivadoTopeYSinSeguirEnlaces() {
        val dir = tmp.newFolder("no-backup-linux")
        val secret = tmp.newFile("secret-outside")
        secret.writeText("SECRET")
        Files.createSymbolicLink(File(dir, LinuxLog.NAME).toPath(), secret.toPath())
        val log = LinuxLog(dir)
        log.append("safe line\n")
        assertEquals("SECRET", secret.readText()) // no se escribió a través del enlace
        assertFalse(Files.isSymbolicLink(log.file.toPath()))
        assertTrue(log.tail()!!.contains("safe line"))
        val big = "x".repeat(100 * 1024) + "\n"
        repeat(6) { log.append(big) }
        assertTrue(log.file.length() <= LinuxLog.MAX_BYTES)
        assertTrue(Files.isRegularFile(log.file.toPath()))
    }

    @Test fun timeoutMataElArbolLiberaElGateYLaOfertaVuelveAPendiente() {
        val work = tmp.newFolder("work")
        val pidFile = File(work, "pids")
        val script = "sleep 120 & echo \$! >> pids; sleep 120 & echo \$! >> pids; echo \$\$ >> pids; wait"
        val rootfs = tmp.newFolder("rootfs")
        val linuxDir = tmp.newFolder("linux")
        val managed = ManagedLinux(linuxDir)
        assertTrue(managed.answerOffer(true))
        assertTrue(managed.installPending())
        val owner = Any()
        assertTrue(ProotGate.tryAcquire(rootfs, owner))
        val code: Int
        try {
            code = ExtrasProcess.run(
                listOf("sh", "-c", script),
                log = { },
                timeoutMs = 400L,
                env = mapOf("PATH" to "/usr/bin:/bin", "HOME" to work.path),
                dir = work,
            )
            val st = managed.finishInstall(code, rootfs)
            assertTrue(st is PackageInstall.Failed)
            assertEquals(LinuxPrefs.Offer.NONE, managed.prefs.offer)
            assertFalse(managed.installPending())
        } finally {
            ProotGate.release(rootfs, owner)
        }
        assertEquals(-1, code)
        assumeTrue("el script debió dejar pids", pidFile.isFile)
        val pids = pidFile.readLines().mapNotNull { it.trim().toLongOrNull() }
        assertTrue("se esperaban procesos hijos, pids=$pids", pids.size >= 2)
        Thread.sleep(100)
        val alive = pids.filter { pid -> File("/proc/$pid").exists() }
        assertTrue("no debía quedar ningún proceso vivo: $alive", alive.isEmpty())
        assertTrue(ProotGate.tryAcquire(rootfs, Any()))
 // Pendiente: no Done ni desactivada (DECLINED); se volverá a ofrecer.
        assertEquals(LinuxPrefs.Offer.NONE, managed.prefs.offer)
        assertFalse(managed.prefs.offer == LinuxPrefs.Offer.DONE)
        assertFalse(managed.prefs.offer == LinuxPrefs.Offer.DECLINED)
    }

 // ------------------------------------------------------------ trap EXIT / nonce

    @Test fun marcaDeSalidaDeUnHijoNoDetieneLinux() {
        val c = controller()
        val n = startFree(c)
        c.onRaw("CLEAN\n")
        c.onRaw("\u001b]6973;;x;0\u0007")
        c.onRaw("\u001b]6973;deadbeefdeadbeefdeadbeefdeadbeef;x;0\u0007")
        c.onRaw("\u001b]6973;${"0".repeat(32)};x;127\u0007")
        assertEquals(LinuxPhase.FREE, c.state.phase)
        assertTrue(events.none { it is LinuxEvent.Stopped })
        assertTrue(n.length == 32)
    }

    @Test fun nonceDeTrapExitNoSeExportaAlHijoYUnaMarcaFalsaNoSale() {
        assumeTrue(bash() != null)
        val home = tmp.newFolder()
        val nonce = Nonce.create()
        val n = String(nonce.bytes(), Charsets.US_ASCII)
        val pb = ProcessBuilder(bash()!!.path, "--norc", "--noprofile", "-i").redirectErrorStream(true)
        pb.environment().apply { clear(); put("HOME", home.path); put("PATH", "/usr/bin:/bin"); put("TERM", "dumb") }
        pb.directory(home)
        val p = pb.start()
        val sb = StringBuilder()
        val t = Thread { sb.append(p.inputStream.readBytes().toString(Charsets.UTF_8)) }.apply { start() }
        p.outputStream.use { o ->
            val init = ShellScripts.init(nonce, b64(home.path)); o.write(init); init.fill(0)
            val child = " bash --norc --noprofile -c 'if env | grep -q ^__tl_n=; then echo EXPORTED; else echo CLEAN; fi; printf \"\\033]6973;;x;0\\007\"; printf \"\\033]6973;deadbeefdeadbeefdeadbeefdeadbeef;x;0\\007\"'\n"
            o.write(child.toByteArray())
            o.write(" ( exit 3 )\n".toByteArray())
            o.write(" echo AFTER\n".toByteArray())
        }
        assertTrue(p.waitFor(20, TimeUnit.SECONDS))
        t.join(5_000)
        val text = sb.toString()
        assertTrue(text, text.contains("CLEAN"))
        assertFalse(text, text.contains("EXPORTED"))
        val marks = Regex("\u001b]6973;$n;x;(\\d+)\u0007").findAll(text).toList()
 // Solo la del bash principal al cerrar stdin (EOF). Ni el hijo ni el subshell `( exit 3 )`.
        assertEquals(text, 1, marks.size)
        assertTrue(text.contains("AFTER"))
    }

    /** Bash answers «There are stopped jobs.» or «too many arguments» and stays: the terminal must go on. */
    @Test fun unExitQueBashRechazaNoDejaLaTerminalMuda() {
        val c = controller()
        val n = startFree(c)
        c.submit("exit 1 2")
        c.onRaw("exit\r\nbash: exit: too many arguments\r\n\u001b]6973;$n;p;1;${b64("/home/user")}\u0007")
        assertEquals(LinuxPhase.FREE, c.state.phase)
        c.submit("echo sigo")
        assertEquals("echo sigo\n", raw.writes.last())
        c.onRaw("\u001b]6973;$n;p;0;${b64("/home/user")}\u0007")
        c.submit("exit")
        c.onRaw("\u001b]6973;$n;x;0\u0007")
        c.onExit(0)
        assertEquals(LinuxStopReason.EXIT, events.filterIsInstance<LinuxEvent.Stopped>().single().reason)
    }

 /** Caso de BUILD: `grok` (127) y luego `exit` → salida pedida, sin código. */
    @Test fun grokLuegoExitEsLinuxStoppedSinCodigo() {
        val c = controller()
        val n = startFree(c)
        c.submit("grok")
        c.onRaw("bash: grok: command not found\r\n\u001b]6973;$n;p;127;${b64("/home/user")}\u0007")
        c.submit("exit")
        c.onRaw("\u001b]6973;$n;x;127\u0007")
        c.onExit(127, "\n[Linux ended: exit code 127]\n")
        val text = out.joinToString("")
        assertFalse(text.contains("Linux ended"))
        val st = events.filterIsInstance<LinuxEvent.Stopped>().single()
        assertEquals(LinuxStopReason.EXIT, st.reason)
        assertNull(st.exitCode)
    }

    @Test fun linuxLogIncluyeHostQueRecibeProot() {
        val log = LinuxDiagnostics.logText(
            "t", listOf("android: x"),
            ProotCommand.Spec("p", listOf("p", "-r"), listOf("PATH=/bin", "PROOT_HOSTNAME=dev"), "/"),
            listOf("libproot.so: 1 bytes"), 0, 10, "ok\n",
        )
        assertTrue(log, log.contains("host=dev"))
        assertFalse(log.contains("password") || log.contains("PASSWORD"))
    }

 // ------------------------------------------------------------ contraseña: alta = sendSecret, sin trim

    @Test fun altaYSendSecretUsanLosMismosBytesSinTrimNiNormalizar() {
        val salt = "abcdefghijklmnop"
        for (pw in listOf(" hunter2 ", "Hunter2", "  ñé  ", "😀 pass  ", " SecretÑé😀 ")) {
            val chars = pw.toCharArray()
            assertTrue(pw, LinuxUser.validPassword(chars))
            val line = LinuxUser.passwordLine(chars) // lo que arma el alta (UTF-8 + '\\n')
            val forHash = line.copyOf(line.size - 1) // FullLinux.setFirstBootPassword: sin el salto
            val forPty = SecretInput.utf8(chars, newline = true) // sendSecret
            assertArrayEquals(pw, line, forPty)
            assertArrayEquals(pw, forHash, forPty.copyOf(forPty.size - 1))
            val hashed = Sha512Crypt.hash(forHash, salt)
            val trimmed = pw.trim().toByteArray(Charsets.UTF_8)
            if (!trimmed.contentEquals(forHash)) {
                assertNotEquals(pw, hashed, Sha512Crypt.hash(trimmed, salt))
            }
            val lowered = pw.lowercase().toByteArray(Charsets.UTF_8)
            if (!lowered.contentEquals(forHash)) {
                assertNotEquals(pw, hashed, Sha512Crypt.hash(lowered, salt))
            }
            SecretInput.wipe(forPty); line.fill(0); forHash.fill(0); chars.fill('\u0000')
        }
    }
}
