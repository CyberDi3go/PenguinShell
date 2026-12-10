/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import io.github.cyberdi3go.penguinshell.api.LinuxEvent
import io.github.cyberdi3go.penguinshell.api.LinuxPhase
import io.github.cyberdi3go.penguinshell.api.LinuxStopReason
import io.github.cyberdi3go.penguinshell.api.PackageInstall
import io.github.cyberdi3go.penguinshell.core.Nonce
import io.github.cyberdi3go.penguinshell.core.PromptFormat
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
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
import java.util.Base64
import java.util.Collections
import java.util.concurrent.TimeUnit

/** prompt único, oferta en proot aparte, exit limpio, cola de arranque y tamaño. */
@OptIn(DelicateCoroutinesApi::class)
class R7UnifyTest {
    @get:Rule val tmp = TemporaryFolder()

    @After fun gate() = ProotGate.resetForTest()

    private class FakeRaw : RawShell {
        override val pid = 200
        val writes: MutableList<String> = Collections.synchronizedList(mutableListOf())
        val sizes: MutableList<Pair<Int, Int>> = Collections.synchronizedList(mutableListOf())
        var echo: Boolean? = true
        var closed = 0
        override fun write(text: String) { writes += text }
        override fun writeBytes(bytes: ByteArray) { writes += String(bytes, Charsets.UTF_8) }
        override fun echoEnabled() = echo
        override fun resize(cols: Int, rows: Int) { sizes += cols to rows }
        override fun close() { closed++ }
    }

    private class FakeProbe : ProcProbe {
        override fun userBash(prootPid: Int) = 201
        override fun extraProcesses(known: Set<Int>): Int = 0
        override fun rootShell(userBash: Int): List<Int>? = null
    }

    private val raw = FakeRaw()
    private val events: MutableList<LinuxEvent> = Collections.synchronizedList(mutableListOf())
    private val out: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private lateinit var prefs: LinuxPrefs

    private fun controller(host: String = "android"): ShellController {
        prefs = LinuxPrefs(File(tmp.root, "prefs"))
        val c = ShellController(raw, FakeProbe(), prefs, "user", { host }, { true }, object : ShellController.Listener {
            override fun onEvent(event: LinuxEvent) { events += event }
        }, clock = { 1_000_000L })
        GlobalScope.launch(Dispatchers.Unconfined) { c.output.collect { out += it } }
        return c
    }

    private fun b64(s: String) = Base64.getEncoder().encodeToString(s.toByteArray())
    private fun nonceOf(c: FakeRaw) = Regex("^ __tl_n=([0-9a-f]{32});").find(c.writes.first { it.startsWith(" __tl_n=") })!!.groupValues[1]
    private fun mark(n: String, cwd: String, code: Int = 0) = "\u001b]6973;$n;p;$code;${b64(cwd)}\u0007"
    private fun xmark(n: String, code: Int) = "\u001b]6973;$n;x;$code\u0007"

    private fun startFree(c: ShellController, cwd: String = "/home/user"): String {
        c.start()
        val n = nonceOf(raw)
        c.onRaw(" __tl_n=…\r\n")
        c.onRaw(mark(n, cwd))
        assertEquals(LinuxPhase.FREE, c.state.phase)
        return n
    }

 /** Lo mismo que hace el ViewModel con el estado ([io.github.cyberdi3go.penguinshell.ui.TerminalViewModel.promptString]). */
    private fun prompt(s: io.github.cyberdi3go.penguinshell.api.LinuxShellState, launcherUser: String = "user") =
        PromptFormat.render(s.user ?: launcherUser, s.host, s.cwd ?: "~", s.root && s.phase != LinuxPhase.STOPPED)

 // ------------------------------------------------------------ 1. prompt único

    @Test fun promptIgualParadoArrancandoArrancadoYRoot() {
        val dir = tmp.newFolder("linux")
        val m = ManagedLinux(dir)
        m.prefs.cwd = "/home/user/src"
        m.idleState(true, "user", "dev")
        val stopped = prompt(m.state.value)
        assertEquals("user@dev:~/src $ ", stopped)
 // Arrancando: mismo texto (el cwd aún es el guardado).
        val c = ShellController(raw, FakeProbe(), m.prefs, "user", { "dev" }, { true }, object : ShellController.Listener {
            override fun onState(state: io.github.cyberdi3go.penguinshell.api.LinuxShellState) = m.setState(state)
        }, clock = { 1_000_000L })
        c.prestart()
        assertEquals(LinuxPhase.STARTING, m.state.value.phase)
        assertEquals(stopped, prompt(m.state.value))
        c.start()
        val n = nonceOf(raw)
        c.onRaw(mark(n, "/home/user/src"))
        assertEquals(LinuxPhase.FREE, m.state.value.phase)
        assertEquals(stopped, prompt(m.state.value))
 // Sin cwd guardado: `~` en los dos.
        val m2 = ManagedLinux(tmp.newFolder("linux2"))
        m2.idleState(true, "user", "android")
        assertEquals("user@android:~ $ ", prompt(m2.state.value))
        assertEquals("root@dev:~# ", PromptFormat.render("user", "dev", "~", root = true))
    }

    @Test fun promptPintadoPorLaAppNoEsMarcaNiDaRoot() {
        val c = controller()
        startFree(c)
        c.submit("cat x")
        c.onRaw(PromptFormat.render("user", "android") + PromptFormat.render("root", "android", "~", true) + "\r\n")
        assertEquals(LinuxPhase.BUSY, c.state.phase)
        assertFalse(c.state.root)
        assertFalse(c.hasRootNonce)
    }

    private fun bash(): File? = listOf("/bin/bash", "/usr/bin/bash").map(::File).firstOrNull { it.canExecute() }

    private fun runScript(script: String, home: File): String {
        val pb = ProcessBuilder(bash()!!.path, "--norc", "--noprofile", "-c", script).redirectErrorStream(true)
        pb.environment().apply { clear(); put("HOME", home.path); put("PATH", "/usr/bin:/bin"); put("RC", File(home, "rc").path) }
        pb.directory(home)
        val p = pb.start()
        val o = p.inputStream.readBytes().toString(Charsets.UTF_8)
        assertTrue(p.waitFor(20, TimeUnit.SECONDS))
        return o
    }

    @Test fun ps1RealDeBashCoincideCaracterACaracter() {
        assumeTrue(bash() != null)
        val user = String(ProcessBuilder("id", "-un").start().inputStream.readBytes()).trim()
        val isRoot = String(ProcessBuilder("id", "-u").start().inputStream.readBytes()).trim() == "0"
        for (host in listOf("android", "dev", "mi-movil-2")) {
            val home = tmp.newFolder()
            File(home, "rc").writeText(ShellScripts.withBashrcBlock("# debian\n", host))
            File(home, "src").mkdirs()
            val got = runScript("PS1=x; . \"\$RC\"; cd ~; printf '%s\\n' \"\${PS1@P}\"; cd ~/src; printf '%s\\n' \"\${PS1@P}\"; cd /tmp; printf '%s\\n' \"\${PS1@P}\"", home).lines()
            val exp = listOf("~", "~/src", "/tmp").map { PromptFormat.render(PromptFormat.Segments(user, host, it, if (isRoot) '#' else '$')) }
            assertEquals(host, exp, got.take(3))
 // Variante de root (la que elige `EUID=0`), evaluada por bash.
            val r = runScript("PS1='${PromptFormat.ps1(host, true)}'; printf '%s\\n' \"\${PS1@P}\"", home).lines().first()
            assertEquals(PromptFormat.Segments(user, host, "~", '#').text, r)
        }
    }

    @Test fun hostnameEscapadoEnPs1NoEjecutaNada() {
        assumeTrue(bash() != null)
        val pwn = File(tmp.root, "pwn")
        for (bad in listOf("\$(touch ${pwn.path})", "`touch ${pwn.path}`", "\\[\$(touch ${pwn.path})\\]", "a'b\$(touch ${pwn.path})")) {
            assertFalse(io.github.cyberdi3go.penguinshell.core.HostnameRule.isValid(bad))
 // ps1() nunca deja pasar uno no válido (usa el de por defecto)…
            assertEquals("\\u@android:\\w $ ", PromptFormat.ps1(bad, false))
 // …y aun escapado a mano, bash no lo ejecuta.
            val esc = PromptFormat.escapePs1(bad)
            val home = tmp.newFolder()
            val got = runScript("shopt -s promptvars; PS1='$esc'; printf '%s\\n' \"\${PS1@P}\"", home)
            assertFalse(bad, pwn.exists())
            assertTrue(got, got.contains("touch"))
        }
    }

    @Test fun hostnameSeAplicaAlRootfsYAlSiguienteArranque() {
        val rootfs = tmp.newFolder("rootfs")
        File(rootfs, "etc").mkdirs()
        File(rootfs, "etc/bash.bashrc").writeText("# debian\n")
        Bootstrap.writeHostname(rootfs, "dev")
        assertEquals("dev\n", File(rootfs, "etc/hostname").readText())
        assertTrue(File(rootfs, "etc/hosts").readText().contains("127.0.1.1 dev"))
        val rc = File(rootfs, "etc/bash.bashrc").readText()
        assertTrue(rc, rc.contains(PromptFormat.ps1("dev", false)) && rc.contains(PromptFormat.ps1("dev", true)))
        assertFalse(rc.contains("\\h"))
        val spec = ProotCommand.build(File("/n"), rootfs, File("/t"), user = "user", host = "dev")
        assertTrue(spec.env.contains("PROOT_HOSTNAME=dev"))
 // Estado parado y arrancado con el host guardado (no el de por defecto).
        val m = ManagedLinux(tmp.newFolder("linux"))
        m.idleState(true, "user", ManagedLinux.host("dev"))
        assertEquals("user@dev:~ $ ", prompt(m.state.value))
        val c = controller(host = "dev")
        startFree(c)
        assertEquals("user@dev:~ $ ", prompt(c.state))
    }

 // ------------------------------------------------------------ 3. exit limpio

    @Test fun exitTrasOrdenNoEncontradaEsLimpio() {
        for (case in listOf("grok" to 127, "false" to 1, "exit 3" to 3)) {
            events.clear(); out.clear(); raw.writes.clear()
            val c = controller()
            val n = startFree(c)
            c.submit(case.first)
            c.onRaw("bash: grok: command not found\r\n" + mark(n, "/home/user", case.second))
            c.submit("exit")
            c.onRaw(xmark(n, case.second))
            c.onExit(case.second, "\n[Linux ended: exit code ${case.second}]\n")
            val text = out.joinToString("")
            assertFalse(case.first, text.contains("Linux ended"))
            val st = events.filterIsInstance<LinuxEvent.Stopped>().single()
            assertEquals(LinuxStopReason.EXIT, st.reason)
            assertNull(st.exitCode)
        }
    }

    @Test fun ctrlDEnPromptValidoEsLimpio() {
        val c = controller()
        val n = startFree(c)
        c.write("\u0004")
        c.onRaw("exit\r\n" + xmark(n, 127))
        c.onExit(127, "\n[Linux ended: exit code 127]\n")
        assertFalse(out.joinToString("").contains("Linux ended"))
        assertEquals(LinuxStopReason.EXIT, events.filterIsInstance<LinuxEvent.Stopped>().single().reason)
    }

    @Test fun senalOFalloRealSigueMostrandoElCodigo() {
        val c = controller()
        val n = startFree(c)
 // Marca de salida falsa (otro nonce) o de root: no cuenta.
        c.onRaw(xmark("0123456789abcdef0123456789abcdef", 0))
        c.onExit(137, "\n[Linux ended: exit code 137, killed by SIGKILL]\n")
        assertTrue(out.joinToString("").contains("[Linux ended: exit code 137"))
        val st = events.filterIsInstance<LinuxEvent.Stopped>().single()
        assertEquals(LinuxStopReason.CRASHED, st.reason)
        assertEquals(137, st.exitCode)
        assertTrue(n.isNotEmpty())
 // Fallo antes de bash (p. ej. reparación con código 3 o proot que no arranca): se dice.
        out.clear(); events.clear()
        val c2 = controller()
        c2.prestart()
        c2.submit("ls")
        c2.startFailed("linux: cannot start Debian (repair failed: exit 3). Type 'linux log' for details.")
        val t = out.joinToString("")
        assertTrue(t, t.contains("cannot start Debian") && t.contains("1 queued command(s) discarded"))
        assertEquals(LinuxStopReason.CRASHED, events.filterIsInstance<LinuxEvent.Stopped>().single().reason)
    }

 /** bash real: el trap EXIT avisa con el nonce y el código ($? da igual) en `exit`, `exit 3` y EOF. */
    @Test fun bashRealTrapExitConNonce() {
        assumeTrue(bash() != null)
        for ((lines, code) in listOf(listOf("grok_no_existe\n", "exit\n") to 127, listOf("exit 3\n") to 3, listOf("true\n") to 0)) {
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
                lines.forEach { o.write(it.toByteArray()) }
            } // sin `exit`: EOF (como Ctrl+D)
            assertTrue(p.waitFor(20, TimeUnit.SECONDS))
            t.join(5_000)
            val m = Regex("\u001b]6973;$n;x;(\\d+)\u0007").find(sb.toString())
            assertTrue(sb.toString(), m != null)
            assertEquals(code, m!!.groupValues[1].toInt())
        }
    }

 // ------------------------------------------------------------ 2. cola de arranque

    @Test fun ordenesDuranteElArranqueSalenEnOrdenConSuPrompt() {
        val c = controller()
        c.prestart()
        c.submit("ls")
        c.submit("ls")
        c.write("pwd\r") // tecleo crudo arrancando: a la cola, no a la PTY
        assertTrue("nada a la PTY antes de bash", raw.writes.isEmpty())
        assertEquals(3, c.state.queued)
        c.start()
        val n = nonceOf(raw)
        c.onRaw(" __tl_n=…\r\n")
        assertTrue("sin eco suelto", out.isEmpty())
        c.onRaw(mark(n, "/home/user"))
        assertEquals(listOf("ls\n"), raw.writes.drop(1))
        c.onRaw("ls\r\na b\r\n" + mark(n, "/home/user"))
        assertEquals(listOf("ls\n", "ls\n"), raw.writes.drop(1))
        c.onRaw("ls\r\na b\r\n" + mark(n, "/home/user"))
        c.onRaw("pwd\r\n/home/user\r\n" + mark(n, "/home/user"))
        assertEquals(listOf("ls\n", "ls\n", "pwd\n"), raw.writes.drop(1))
        assertEquals(listOf("ls", "ls", "pwd"), events.filterIsInstance<LinuxEvent.QueuedRun>().map { it.command })
        assertEquals("a b\r\na b\r\n/home/user\r\n", out.joinToString(""))
        assertEquals(0, c.state.queued)
    }

    @Test fun colaNoSeVaciaEnUnaContrasenaCtrlCLaVaciaYTieneTope() {
        val c = controller()
        c.prestart()
        c.submit("sudo apt update")
        c.submit("echo hola")
        c.writeBytes("secreto\n".toByteArray()) // una contraseña arrancando: se descarta, nunca se encola
        assertEquals(2, c.state.queued)
        c.start()
        val n = nonceOf(raw)
        c.onRaw(mark(n, "/home/user"))
        assertEquals(listOf("sudo apt update\n"), raw.writes.drop(1))
        c.onRaw("sudo apt update\r\n[sudo] password for user: ")
        assertEquals("sin marca no sale la siguiente", listOf("sudo apt update\n"), raw.writes.drop(1))
        assertEquals(false, c.echoEnabled())
        c.write("\u0003")
        assertEquals(0, c.state.queued)
 // Tope.
        val c2 = controller()
        c2.prestart()
        repeat(ShellController.MAX_QUEUE + 3) { c2.submit("echo $it") }
        assertEquals(ShellController.MAX_QUEUE, c2.state.queued)
        assertTrue(out.joinToString("").contains("too many commands while starting"))
    }

 // ------------------------------------------------------------ eco efectivo (§24.4.3)

    @Test fun ecoSoloLibrePorMarcaYOcupadoAlInstanteDelIntro() {
        val c = controller()
        raw.echo = false // readline en su prompt
        val n = startFree(c)
        assertEquals(true, c.echoEnabled())
        raw.echo = true // sudo aún no ha quitado el eco
        c.submit("sudo -i")
        assertEquals(LinuxPhase.BUSY, c.state.phase)
        assertEquals("contraseña tecleada por adelantado: oculta", false, c.echoEnabled())
        c.onRaw("root@android:~# " + mark("0123456789abcdef0123456789abcdef", "/root"))
        assertEquals(false, c.echoEnabled())
        c.onRaw(mark(n, "/home/user"))
        assertEquals(true, c.echoEnabled())
        c.write("ls\r")
        assertEquals(LinuxPhase.BUSY, c.state.phase)
        assertEquals(true, c.echoEnabled()) // ls: el termios real
        assertTrue(ShellController.asksSecret("FOO=1 /usr/bin/sudo ls") && ShellController.asksSecret("read -rs pw") && !ShellController.asksSecret("ls -s"))
    }

 // ------------------------------------------------------------ tamaño de la PTY

    @Test fun resizeIdempotenteNuncaCeroYAntesDeArrancarSeAplicaAlArrancar() {
        val c = controller()
        c.prestart()
        c.resize(0, 40); c.resize(120, 0)
        c.resize(132, 41)
        assertTrue(raw.sizes.isEmpty())
        c.start()
        assertEquals(listOf(132 to 41), raw.sizes)
        c.resize(132, 41)
        assertEquals(1, raw.sizes.size)
        c.resize(60, 30) // girar / teclado / letra
        assertEquals(listOf(132 to 41, 60 to 30), raw.sizes)
        assertEquals(60 to 30, c.terminalSize)
    }

 // ------------------------------------------------------------ 2. oferta

    private fun dpkg(rootfs: File, vararg ok: String) {
        File(rootfs, "var/lib/dpkg").mkdirs()
        File(rootfs, "var/lib/dpkg/status").writeText(ok.joinToString("") { "Package: $it\nStatus: install ok installed\n\n" } +
            "Package: procps-old\nStatus: deinstall ok config-files\n\n")
    }

    @Test fun dpkgStatusSinSeguirEnlaces() {
        val r = tmp.newFolder("r")
        dpkg(r, *ShellScripts.EXTRAS.toTypedArray())
        assertTrue(DpkgStatus.allInstalled(r, ShellScripts.EXTRAS))
        val r2 = tmp.newFolder("r2")
        dpkg(r2, "bash-completion", "procps")
        assertFalse(DpkgStatus.allInstalled(r2, ShellScripts.EXTRAS))
        val r3 = tmp.newFolder("r3")
        File(r3, "var/lib").mkdirs()
        java.nio.file.Files.createSymbolicLink(File(r3, "var/lib/dpkg").toPath(), File(r, "var/lib/dpkg").toPath())
        assertFalse("enlace: no se sigue", DpkgStatus.allInstalled(r3, ShellScripts.EXTRAS))
    }

    private fun sequence(rootfs: File, m: ManagedLinux, c: ShellController, order: MutableList<String>, code: Int, installed: Boolean) =
        StartSequence(rootfs, c,
            repair = { order += "repair" },
            installPending = { m.installPending() },
            install = {
                order += "install"
                c.setPackageInstall(PackageInstall.Running)
                assertTrue("la shell aún no existe", raw.writes.isEmpty())
                c.submit("ls") // lo que teclea el usuario mientras dura
                if (installed) dpkg(rootfs, *ShellScripts.EXTRAS.toTypedArray())
                code
            },
            onInstalled = { k -> c.setPackageInstall(m.finishInstall(k, rootfs)) },
            startShell = { order += "shell"; c.start() },
            onFailed = { e -> order += "failed:${e.message}" })

    @Test fun ofertaAceptadaOrdenReparacionInstalacionShellSinTocarLaPty() {
        val rootfs = tmp.newFolder("rootfs")
        val m = ManagedLinux(tmp.newFolder("linux"))
        assertTrue(m.maybeOffer(rootfs, false))
        assertTrue(m.answerOffer(true))
        val c = controller()
        c.prestart()
        val order = mutableListOf<String>()
        assertTrue(sequence(rootfs, m, c, order, 0, installed = true).run())
        assertEquals(listOf("repair", "install", "shell"), order)
        assertEquals(PackageInstall.Done, c.state.packageInstall)
        assertEquals(LinuxPrefs.Offer.DONE, m.prefs.offer)
 // Nada de la instalación en la PTY del usuario: solo la línea de arranque.
        assertEquals(1, raw.writes.size)
        assertFalse(raw.writes.any { it.contains("apt") || it.contains("sudo") })
 // Lo tecleado durante la instalación sale después, intacto.
        c.onRaw(mark(nonceOf(raw), "/home/user"))
        assertEquals("ls\n", raw.writes.last())
 // Y no se vuelve a ofrecer.
        assertFalse(ManagedLinux(File(tmp.root, "linux")).maybeOffer(rootfs, false))
    }

    @Test fun ofertaFallidaSeVuelveAOfrecerYElNoEsParaSiempre() {
        for ((code, installed) in listOf(100 to false, 0 to false)) {
            val rootfs = tmp.newFolder()
            val dir = tmp.newFolder()
            val m = ManagedLinux(dir)
            m.maybeOffer(rootfs, false); m.answerOffer(true)
            raw.writes.clear()
            val c = controller()
            c.prestart()
            sequence(rootfs, m, c, mutableListOf(), code, installed).run()
            val st = c.state.packageInstall
            assertTrue("$code: $st", st is PackageInstall.Failed && st.message.contains("exit code $code") && st.message.contains("linux log"))
            assertEquals(LinuxPrefs.Offer.NONE, m.prefs.offer)
            assertTrue("se vuelve a ofrecer", ManagedLinux(dir).maybeOffer(rootfs, false))
            ProotGate.resetForTest()
        }
        val m = ManagedLinux(tmp.newFolder())
        val r = tmp.newFolder()
        m.maybeOffer(r, false); m.answerOffer(false)
        assertFalse(m.installPending())
        assertEquals(LinuxPrefs.Offer.DECLINED, m.prefs.offer)
 // dejaba ACCEPTED aunque fallase: se vuelve a preguntar.
        val legacy = tmp.newFolder()
        LinuxPrefs(File(legacy, "prefs")).offer = LinuxPrefs.Offer.ACCEPTED
        assertTrue(ManagedLinux(legacy).maybeOffer(r, false))
    }

    @Test fun nuncaDosProotSobreElMismoRootfs() {
        val rootfs = tmp.newFolder("rootfs")
        val m = ManagedLinux(tmp.newFolder("linux"))
        val live = Any()
        assertTrue(ProotGate.tryAcquire(rootfs, live)) // sesión del usuario viva
        val c = controller()
        c.prestart()
        val order = mutableListOf<String>()
        assertFalse(sequence(rootfs, m, c, order, 0, true).run())
        assertTrue("ni reparación ni instalación con una sesión viva", order.isEmpty())
        ProotGate.release(rootfs, live)
        assertTrue(sequence(rootfs, m, c, order, 0, true).run())
        assertEquals(listOf("repair", "shell"), order) // sin «sí», no hay instalación
        assertTrue(ProotGate.isHeld(rootfs))
        assertFalse(ProotGate.tryAcquire(rootfs, Any()))
    }

    @Test fun procesoDeInstalacionSinSudoSinPtyYSinStdin() {
        val spec = ProotCommand.build(File("/n"), File("/r"), File("/t"), user = null, script = ShellScripts.EXTRAS_SCRIPT)
        assertTrue(spec.argv.contains("-0"))
        assertFalse(spec.argv.any { it.contains("sudo") })
        assertEquals(ShellScripts.EXTRAS_SCRIPT, spec.argv.last())
 // ExtrasProcess: stdin cerrado (nada tecleado puede llegar) y salida solo al log.
        assumeTrue(File("/bin/sh").canExecute())
        val log = StringBuilder()
        val code = ExtrasProcess.run(ProotCommand.Spec("/bin/sh", listOf("/bin/sh", "-c", "read x || echo stdin-cerrado; [ -t 0 ] || echo sin-tty; exit 7"), listOf("PATH=/bin:/usr/bin"), "/"), log = { log.append(it) })
        assertEquals(7, code)
        assertTrue(log.toString(), log.contains("stdin-cerrado") && log.contains("sin-tty"))
    }
}
