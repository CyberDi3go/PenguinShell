/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.api.LinuxEvent
import org.nivoshell.penguinshell.api.LinuxPhase
import org.nivoshell.penguinshell.core.LineRouter
import org.nivoshell.penguinshell.core.PromptFormat
import org.nivoshell.penguinshell.core.TabCompletion
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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

/** sesión persistente, root con nonce propio, inactividad, TAB, caché del PATH, /proc. */
@OptIn(DelicateCoroutinesApi::class)
class R6ShellTest {
    @get:Rule val tmp = TemporaryFolder()

 // ------------------------------------------------------------ dobles

    private class FakeRaw : RawShell {
        override val pid = 200
        val writes: MutableList<String> = Collections.synchronizedList(mutableListOf())
        var echo: Boolean? = true
        var closed = 0
        override fun write(text: String) { writes += text }
        override fun writeBytes(bytes: ByteArray) { writes += String(bytes, Charsets.UTF_8) }
        override fun echoEnabled() = echo
        override fun resize(cols: Int, rows: Int) = Unit
        override fun close() { closed++ }
    }

    private class FakeProbe : ProcProbe {
        var extra = 0
        var chain: List<Int>? = null
        var lastKnown: Set<Int> = emptySet()
        override fun userBash(prootPid: Int) = 201
        override fun extraProcesses(known: Set<Int>): Int { lastKnown = known; return extra }
        override fun rootShell(userBash: Int): List<Int>? = if (userBash == 201) chain else null
    }

    private var now = 1_000_000L
    private val raw = FakeRaw()
    private val probe = FakeProbe()
    private val events = mutableListOf<LinuxEvent>()
    private val out: MutableList<String> = Collections.synchronizedList(mutableListOf())

    private fun controller(prefs: LinuxPrefs = LinuxPrefs(File(tmp.root, "prefs")), dirs: (String) -> Boolean = { true }): ShellController {
        val c = ShellController(raw, probe, prefs, "user", { "android" }, dirs, object : ShellController.Listener {
            override fun onEvent(event: LinuxEvent) { events += event }
        }, clock = { now })
        GlobalScope.launch(Dispatchers.Unconfined) { c.output.collect { out += it } }
        return c
    }

    private val nonceRe = Regex("^ __tl_n=([0-9a-f]{32});")
    private fun nonceOf(w: String) = nonceRe.find(w)!!.groupValues[1]
    private fun b64(s: String) = Base64.getEncoder().encodeToString(s.toByteArray())
    private fun mark(n: String, cwd: String, code: Int = 0) = "\u001b]6973;$n;p;$code;${b64(cwd)}\u0007"
    private fun cmark(n: String, vararg c: String) =
        "\u001b]6973;$n;c;${Base64.getEncoder().encodeToString(c.joinToString("") { "$it\u0000" }.toByteArray())}\u0007"
    private fun tickFor(ms: Long) { val end = now + ms; while (now < end) { now += 500; ctrlRef?.tick() } }
    private var ctrlRef: ShellController? = null

 /** Arranca y deja la shell de usuario libre en ~; devuelve el nonce de usuario. */
    private fun startFree(c: ShellController): String {
        ctrlRef = c
        c.start()
        val n = nonceOf(raw.writes[0])
        c.onRaw(" __tl_n=…eco de la línea de arranque…\r\n")
        c.onRaw(mark(n, "/home/user"))
        assertEquals(LinuxPhase.FREE, c.state.phase)
        return n
    }

 // ------------------------------------------------------------ arranque y marcas

    @Test fun elPromptPropioDeBashAntesDeArrancarNoSeVe() {
        val c = controller()
        c.prestart()
        c.onRaw("\u001b[?2004hbash-5.2\$ ")
        startFree(c)
        assertTrue("texto suelto: $out", out.none { "bash-5.2" in it })
    }

    @Test fun unArranqueLentoNoDescubreLaLineaOculta() {
        val c = controller()
        ctrlRef = c
        c.start()
        c.onRaw("bash-5.2\$ __tl_n=…")
        tickFor(12_000)
        c.onRaw("resto del eco\r\n")
        assertEquals(LinuxPhase.STARTING, c.state.phase)
        assertTrue("texto suelto: $out", out.isEmpty())
        // Si la marca no llega nunca, la salida se acaba enseñando para poder ver qué pasa.
        tickFor(10_000)
        c.onRaw("aviso\n")
        assertEquals(LinuxPhase.BUSY, c.state.phase)
        assertTrue(out.any { "aviso" in it })
    }

    @Test fun arranqueOcultoNonceNoExportadoNiVisible() {
        val c = controller()
        val n = startFree(c)
        val init = raw.writes[0]
        assertTrue(init.startsWith(" ")) // espacio: fuera del historial
        assertTrue(init.contains("declare +x __tl_n"))
        assertFalse(init.contains("export"))
        assertTrue(init.contains("HISTCONTROL=\"ignorespace"))
        assertTrue(init.contains("PROMPT_COMMAND=__tl_mark"))
        assertTrue(out.none { it.contains(n) || it.contains("__tl_n") })
        assertEquals("~", c.state.cwd)
        assertTrue(events.contains(LinuxEvent.Started))
    }

    @Test fun marcaFalsaSinNonceNoLiberaYSePintaComoTexto() {
        val c = controller()
        startFree(c)
        c.submit("cat fichero")
        assertEquals(LinuxPhase.BUSY, c.state.phase)
        c.onRaw("cat fichero\r\nhola" + mark("0123456789abcdef0123456789abcdef", "/"))
        assertEquals(LinuxPhase.BUSY, c.state.phase)
        val text = out.joinToString("")
        assertTrue(text.contains("^[]6973;0123"))
        assertFalse(text.contains("\u001b]6973"))
        assertFalse("eco de readline no repetido", text.contains("cat fichero"))
    }

    @Test fun cwdGuardadoYSiYaNoExisteVuelveACasa() {
        val prefs = LinuxPrefs(File(tmp.root, "prefs"))
        prefs.cwd = "/home/user/proyecto"
        controller(prefs) { false }.start()
        assertTrue(raw.writes[0].contains("'${b64("/home/user")}'"))
        raw.writes.clear()
        controller(prefs) { it == "/home/user/proyecto" }.start()
        assertTrue(raw.writes[0].contains("'${b64("/home/user/proyecto")}'"))
    }

    @Test fun cwdDeLaMarcaSeGuardaEnPrefs() {
        val prefs = LinuxPrefs(File(tmp.root, "prefs"))
        val c = controller(prefs)
        val n = startFree(c)
        c.submit("cd src")
        c.onRaw(mark(n, "/home/user/src"))
        assertEquals("~/src", c.state.cwd)
        assertEquals("/home/user/src", LinuxPrefs(File(tmp.root, "prefs")).cwd)
    }

 // ------------------------------------------------------------ root

    @Test fun sudoIYExitIdaYVueltaConPromptCorrecto() {
        val c = controller()
        val n = startFree(c)
        val r = LineRouter.decide("su -", LineRouter.Context({ false }, { false }))
        assertEquals("sudo -i", r.command); assertTrue(r.rootSwitch)
        c.submit(r.command, r.rootSwitch)
        assertEquals("sudo -i\n", raw.writes.last())
 // Pidiendo la contraseña: aún no hay bash de root en primer plano → nada.
        raw.echo = false; tickFor(2_000)
        assertEquals(2, raw.writes.size)
 // Contraseña aceptada: /proc confirma bash ← sudo ← nuestra bash.
        raw.echo = true; probe.chain = listOf(202, 203)
        tickFor(500)
        assertEquals(3, raw.writes.size)
        val rootLine = raw.writes.last()
        val rn = nonceOf(rootLine)
        assertNotEquals(n, rn)
        assertFalse(rootLine.contains(" cd ")) // sin tocar el cwd de root
        assertTrue(c.hasRootNonce); assertFalse(c.isRoot)
        c.onRaw("#eco oculto de la inyección\r\n" + mark(rn, "/root"))
        assertTrue(c.isRoot)
        assertTrue(out.none { it.contains(rn) || it.contains("eco oculto") })
        val s = c.state
        assertEquals("root@android:~# ", PromptFormat.render(s.user!!, s.host, s.cwd, s.root))
 // En root, `exit` va a bash y no para Linux.
        val ex = LineRouter.decide("exit", LineRouter.Context({ it == "exit" }, { false }, rootShell = true))
        assertEquals(LineRouter.Target.LINUX, ex.target)
        c.submit(ex.command)
        c.onRaw("exit\r\nlogout\r\n" + mark(n, "/home/user"))
        assertFalse(c.isRoot); assertFalse(c.hasRootNonce)
        val u = c.state
        assertEquals("user@android:~ $ ", PromptFormat.render(u.user!!, u.host, u.cwd, u.root))
        assertEquals(LinuxPhase.FREE, u.phase)
 // El nonce de root ya no vale: su marca se pinta como texto.
        c.onRaw(mark(rn, "/root"))
        assertFalse(c.isRoot)
        assertTrue(out.joinToString("").contains("^[]6973;$rn"))
    }

    @Test fun promptDeRootFalsoNoRecibeNonceNiSeInyectaNada() {
        val c = controller()
        val n = startFree(c)
        probe.chain = listOf(202, 203) // aunque /proc dijera que sí…
        c.submit("python3 finge.py") // …sin sudo -i del reparto no se arma nada
        c.onRaw("root@android:~# ")
        tickFor(40_000)
        assertEquals(listOf("python3 finge.py\n"), raw.writes.drop(1))
        assertFalse(c.hasRootNonce); assertFalse(c.isRoot)
 // sudo -i del reparto, pero el primer plano no es bash hija de sudo: nada en 30 s.
        c.onRaw(mark(n, "/home/user"))
        probe.chain = null
        c.submit("sudo -i", rootSwitch = true)
        c.onRaw("root@android:~# ")
        tickFor(31_000)
        probe.chain = listOf(202, 203) // fuera de la ventana: ya no se inyecta
        tickFor(5_000)
        assertEquals(listOf("python3 finge.py\n", "sudo -i\n"), raw.writes.drop(1))
        assertFalse(c.hasRootNonce)
        assertEquals(LinuxPhase.BUSY, c.state.phase) // anidada sin marca = ocupada
    }

 // ------------------------------------------------------------ inactividad

    @Test fun inactividadUsuario() {
        val c = controller()
        startFree(c)
        probe.extra = 1 // huérfano de nohup vivo
        tickFor(10 * 60_000L)
        assertFalse(raw.writes.contains(ShellScripts.EXIT))
        assertTrue(probe.lastKnown.containsAll(setOf(200, 201)))
        probe.extra = 0
        c.noteTyping(); tickFor(5_000)
        assertFalse("escribiendo", raw.writes.contains(ShellScripts.EXIT))
        tickFor(6 * 60_000L)
        assertEquals(1, raw.writes.count { it == ShellScripts.EXIT })
        assertEquals(LinuxPhase.STOPPING, c.state.phase)
        tickFor(4_000)
        assertEquals(1, raw.closed) // exit y luego SIGHUP
 // el eco del exit oculto y el «logout» de bash no llegan a la terminal.
        val before = out.size
        c.onRaw(" exit\r\nlogout\r\n")
        assertTrue(out.drop(before).none { it.contains("exit") || it.contains("logout") })
        c.onExit(0)
        assertTrue(events.any { it is LinuxEvent.Stopped && it.reason == org.nivoshell.penguinshell.api.LinuxStopReason.IDLE })
    }

    private fun intoRoot(c: ShellController): String {
        c.submit("sudo -i", true)
        probe.chain = listOf(202, 203)
        now += 500; c.tick()
        val rn = nonceOf(raw.writes.last())
        c.onRaw(mark(rn, "/root"))
        assertTrue(c.isRoot)
        return rn
    }

    @Test fun rootInactivoSinExtrasSePara() {
        val c = controller()
        startFree(c)
        intoRoot(c)
        tickFor(6 * 60_000L)
        assertTrue(probe.lastKnown.containsAll(setOf(200, 201, 202, 203)))
        assertEquals(2, raw.writes.count { it == ShellScripts.EXIT }) // root y usuario
    }

    @Test fun ordenEnMarchaEnRootNoPara() {
        val c = controller()
        startFree(c)
        intoRoot(c)
        c.submit("apt-get upgrade")
        tickFor(30 * 60_000L)
        assertFalse(raw.writes.contains(ShellScripts.EXIT))
        assertEquals(0, raw.closed)
    }

 // ------------------------------------------------------------ TAB

    @Test fun tabLineaPeligrosaNoMandaNadaYConsultaSoloBase64() {
        val c = controller()
        val n = startFree(c)
        val before = raw.writes.size
        for (l in listOf("\$(touch /tmp/pwn)", "ls \$(rm -rf ~)", "ls `id`", "a;b", "ls\nrm", "ls \u001b[2J"))
            assertNull(l, c.completeWords(l))
        assertEquals(before, raw.writes.size)

        var res: List<String>? = null
        val t = Thread { res = c.completeWords("ls /e", 5_000) }.apply { start() }
        val deadline = System.currentTimeMillis() + 5_000
        while (raw.writes.size == before && System.currentTimeMillis() < deadline) Thread.sleep(5)
        val q = raw.writes.last()
        assertEquals(" __tl_c '${b64("ls /e")}'\n", q)
        assertFalse(q.contains("ls /e"))
        c.onRaw(cmark(n, "/etc/", "/e\u001b[31mvil\nname", "/x".repeat(300)) + mark(n, "/home/user"))
        t.join(5_000)
        assertEquals(listOf("/e[31mvilname", "/etc/"), res)
        assertTrue(res!!.all { s -> s.none { it < ' ' } })
        assertEquals(LinuxPhase.FREE, c.state.phase)
        assertTrue(out.none { it.contains("6973") })
    }

 // ------------------------------------------------------------ oferta de paquetes

    @Test fun ofertaUnaSolaVezYNadaSinConfirmar() {
        val dir = tmp.newFolder("linux")
        val rootfs = tmp.newFolder("rootfs")
        val m = ManagedLinux(dir)
        assertFalse("con la instalación a medias, no", m.maybeOffer(rootfs, setupPending = true))
        assertTrue(m.maybeOffer(rootfs, false))
        assertFalse(m.maybeOffer(rootfs, false))
        assertTrue(m.answerOffer(false))
        assertEquals(LinuxPrefs.Offer.DECLINED, m.prefs.offer)
        val again = ManagedLinux(dir)
        assertFalse(again.maybeOffer(rootfs, false))
        assertFalse(again.answerOffer(true)) // un «no» no se convierte en sí sin pregunta
 // sí → solo se apunta (QUEUED); no hay orden para la PTY del usuario.
        val m2 = ManagedLinux(tmp.newFolder("linux2"))
        assertTrue(m2.maybeOffer(rootfs, false))
        assertTrue(m2.answerOffer(true))
        assertEquals(LinuxPrefs.Offer.QUEUED, m2.prefs.offer)
        assertTrue(m2.installPending())
        val sc = ShellScripts.EXTRAS_SCRIPT
        assertFalse(sc.contains("sudo"))
        assertTrue(ShellScripts.EXTRAS.all { sc.contains(it) })
        assertEquals(3, Regex("DEBIAN_FRONTEND=noninteractive apt-get").findAll(sc).count()) // + --fix-broken
 // Con los tres paquetes en dpkg no se ofrece nada (y queda como hecho).
        val full = tmp.newFolder("full")
        File(full, "var/lib/dpkg").mkdirs()
        File(full, "var/lib/dpkg/status").writeText(ShellScripts.EXTRAS.joinToString("") { "Package: $it\nStatus: install ok installed\nVersion: 1\n\n" })
        val m3 = ManagedLinux(tmp.newFolder("linux3"))
        assertFalse(m3.maybeOffer(full, false))
        assertEquals(LinuxPrefs.Offer.DONE, m3.prefs.offer)
    }

    @Test fun setupAptSinDebianFrontendGlobal() {
        val s = LinuxUser.setupScript(org.nivoshell.penguinshell.full.linux.RootfsSpec.Family.APT)
        assertFalse(s.contains("export DEBIAN_FRONTEND"))
        assertTrue(ShellScripts.EXTRAS.all { s.contains(it) })
        s.lines().filter { it.contains("DEBIAN_FRONTEND") }.forEach { assertTrue(it, it.trim().startsWith("DEBIAN_FRONTEND=noninteractive apt-get") || it.contains("&& DEBIAN_FRONTEND=noninteractive apt-get")) }
    }

 // ------------------------------------------------------------ hostname

    @Test fun hostnameEnEtcYPs1Fijo() {
        val rootfs = tmp.newFolder("rf")
        File(rootfs, "etc").mkdirs()
        File(rootfs, "etc/bash.bashrc").writeText("# debian\n")
        Bootstrap.writeHostname(rootfs, "mi-equipo")
        Bootstrap.writeHostname(rootfs, "mi-equipo")
        assertEquals("mi-equipo\n", File(rootfs, "etc/hostname").readText())
        assertTrue(File(rootfs, "etc/hosts").readText().contains("127.0.1.1"))
        val rc = File(rootfs, "etc/bash.bashrc").readText()
        assertEquals(1, Regex(Regex.escape(ShellScripts.BASHRC_BEGIN)).findAll(rc).count())
        assertTrue(rc.contains("@mi-equipo:")); assertFalse(rc.contains("\\h"))
        assertTrue(rc.startsWith("# debian"))
        for (bad in listOf("\u001b[31m", "\$(id)", "a\nb", "a\"b"))
            assertTrue(runCatching { Bootstrap.writeHostname(rootfs, bad) }.isFailure)
        assertEquals("mi-equipo\n", File(rootfs, "etc/hostname").readText())
    }

    @Test fun elBloqueViejoDelBashrcSeSustituyePorElDePenguinShell() {
        val leftover = "# debian\n" +
            ShellScripts.BASHRC_BEGIN_LEGACY + "\nold PS1\n" + ShellScripts.BASHRC_END_LEGACY + "\n# after\n"
        val out = ShellScripts.withBashrcBlock(leftover, "pixel")
        assertFalse(out.contains(ShellScripts.BASHRC_BEGIN_LEGACY))
        assertFalse(out.contains(ShellScripts.BASHRC_END_LEGACY))
        assertEquals(1, Regex(Regex.escape(ShellScripts.BASHRC_BEGIN)).findAll(out).count())
        assertTrue(out.contains(ShellScripts.BASHRC_END))
        assertTrue(out.contains("# debian") && out.contains("# after"))
        assertTrue(out.contains("@pixel:"))
        val again = ShellScripts.withBashrcBlock(out, "pixel")
        assertEquals(1, Regex(Regex.escape(ShellScripts.BASHRC_BEGIN)).findAll(again).count())
        assertFalse(again.contains("old PS1"))
    }

 // ------------------------------------------------------------ caché del PATH

    @Test fun cacheDelPathSinSeguirEnlaces() {
        val rootfs = tmp.newFolder("rootfs")
        val outside = tmp.newFolder("fuera"); File(outside, "malo").apply { writeText(""); setExecutable(true) }
        val ub = File(rootfs, "usr/bin").apply { mkdirs() }
        File(ub, "ls").apply { writeText(""); setExecutable(true) }
        File(ub, "datos.txt").writeText("")
        Files.createSymbolicLink(File(ub, "vi").toPath(), File("/etc/alternatives/vi").toPath())
        Files.createSymbolicLink(File(rootfs, "bin").toPath(), File("usr/bin").toPath())
        File(rootfs, "usr/local").mkdirs()
        Files.createSymbolicLink(File(rootfs, "usr/local/bin").toPath(), outside.toPath())
        File(ub, "a\u001bb").apply { writeText(""); setExecutable(true) }
        val store = File(tmp.root, "path-cache")
        val pc = PathCache(rootfs, store)
        assertEquals(setOf("ls", "vi"), pc.names())
        assertTrue(store.isFile)
        assertEquals(setOf("ls", "vi"), PathCache(rootfs, store).names()) // desde el fichero
        assertFalse(pc.contains("malo")); assertFalse(pc.contains("../ls"))
        File(ub, "nano").apply { writeText(""); setExecutable(true) }
        pc.invalidate()
        assertTrue(pc.contains("nano"))
        assertTrue(PathCache.changesPackages("sudo apt install x"))
        assertTrue(PathCache.changesPackages("dpkg -i a.deb"))
        assertFalse(PathCache.changesPackages("ls"))
    }

 // ------------------------------------------------------------ /proc

    private fun proc(root: File, pid: Int, ppid: Int, uid: Int, name: String, state: Char = 'S', tpgid: Int = -1, argv0: String = name) {
        val d = File(root, "$pid").apply { mkdirs() }
        File(d, "status").writeText("Name:\t$name\nState:\t$state (x)\nPPid:\t$ppid\nUid:\t$uid\t$uid\t$uid\t$uid\n")
        File(d, "cmdline").writeBytes((argv0 + "\u0000").toByteArray())
        File(d, "stat").writeText("$pid ($name) $state $ppid $pid $pid 34816 $tpgid 0 0")
    }

    @Test fun procHuerfanosYCadenaDeRoot() {
        val p = tmp.newFolder("proc")
        proc(p, 100, 1, 10123, "penguinshell")
        proc(p, 200, 100, 10123, "proot")
        proc(p, 201, 200, 10123, "ld-linux", tpgid = 203, argv0 = "/bin/bash") // bajo proot: comm del cargador
        proc(p, 202, 201, 10123, "sudo", tpgid = 203)
        proc(p, 203, 202, 10123, "bash", tpgid = 203, argv0 = "-bash")
        proc(p, 300, 1, 10123, "sleep") // huérfano de nohup
        proc(p, 301, 1, 10123, "defunct", state = 'Z')
        proc(p, 400, 1, 10999, "otro")
        val s = ProcScan(p)
        assertEquals(201, s.userBash(200))
        assertEquals(listOf(202, 203), s.rootShell(201))
        assertEquals(1, s.extraProcesses(10123, setOf(100, 200, 201, 202, 203)))
        assertEquals(3, s.extraProcesses(10123, setOf(100, 200, 201)))
 // Programa que imprime un prompt de root: primer plano python, hija de nuestra bash.
        val q = tmp.newFolder("proc2")
        proc(q, 200, 100, 10123, "proot")
        proc(q, 201, 200, 10123, "bash", tpgid = 210)
        proc(q, 210, 201, 10123, "python3", tpgid = 210)
        assertNull(ProcScan(q).rootShell(201))
 // bash hija de sudo pero ese sudo no es hijo de nuestra bash.
        proc(q, 220, 1, 10123, "sudo")
        proc(q, 221, 220, 10123, "bash")
        File(q, "201/stat").writeText("201 (bash) S 200 201 201 34816 221 0 0")
        assertNull(ProcScan(q).rootShell(201))
    }

 // ------------------------------------------------------------ bash real

    private fun bash(): File? = listOf("/bin/bash", "/usr/bin/bash").map(::File).firstOrNull { it.canExecute() }

 /** Lanza bash -i sin terminal con la línea de arranque y [lines]; devuelve toda la salida. */
    private fun runBash(nonce: org.nivoshell.penguinshell.core.Nonce, lines: List<String>): String {
        val home = tmp.newFolder()
        val pb = ProcessBuilder(bash()!!.path, "--norc", "--noprofile", "-i").redirectErrorStream(true)
        pb.environment().apply { clear(); put("HOME", home.path); put("PATH", "/usr/local/bin:/usr/bin:/bin"); put("TERM", "dumb"); put("HISTFILE", File(home, ".bash_history").path) }
        pb.directory(home)
        val p = pb.start()
        val reader = StringBuilder()
        val t = Thread { reader.append(p.inputStream.readBytes().toString(Charsets.UTF_8)) }.apply { start() }
        p.outputStream.use { o ->
            val init = ShellScripts.init(nonce, b64(home.path))
            o.write(init); init.fill(0)
            for (l in lines) o.write(l.toByteArray())
            o.write(" exit\n".toByteArray())
        }
        assertTrue(p.waitFor(30, TimeUnit.SECONDS))
        t.join(5_000)
        return reader.toString() + "\nHOME=" + home.path
    }

    private fun completions(output: String, n: String): List<List<String>> =
        Regex("\u001b]6973;$n;c;([A-Za-z0-9+/=]*)\u0007").findAll(output).map { m ->
            String(Base64.getDecoder().decode(m.groupValues[1])).split('\u0000').filter { it.isNotEmpty() }
        }.toList()

    @Test fun bashRealConsultaOcultaNoEjecutaSustituciones() {
        assumeTrue("sin bash", bash() != null)
        val pwn = listOf("/tmp/pwn", "/tmp/pwn2", "/tmp/pwn3", "/tmp/pwn4")
        pwn.forEach { File(it).delete() }
        val nonce = org.nivoshell.penguinshell.core.Nonce.create()
        val n = String(nonce.bytes(), Charsets.US_ASCII)
 // Consulta EXACTA del controlador, saltándonos a propósito el filtro de Kotlin.
        val hostile = listOf("ls \$(touch /tmp/pwn)", "ls `touch /tmp/pwn2`", "cd ~\$(touch /tmp/pwn3)", "ls \"\$(touch /tmp/pwn4)\"")
        val q = (listOf("ls /us", "ls --he", "cd /us") + hostile).map { ShellScripts.completionQuery(TabCompletion.encode(it)) }
        val output = runBash(nonce, q)
        pwn.forEach { assertFalse("$it creado: $output", File(it).exists()) }
        val c = completions(output, n)
        assertEquals(output, 7, c.size)
        assertTrue(c[0].toString(), c[0].contains("/usr/"))
        if (File("/usr/share/bash-completion/bash_completion").isFile) assertTrue(c[1].toString(), c[1].contains("--help"))
        assertTrue(c[2].toString(), c[2].contains("/usr/"))
        for (i in 3..6) assertTrue(c[i].toString(), c[i].isEmpty())
 // Marca de prompt con el nonce y el cwd; el nonce no está en el entorno de los hijos.
        assertTrue(Regex("\u001b]6973;$n;p;0;").containsMatchIn(output))
        nonce.wipe()
    }

    @Test fun bashRealNonceFueraDelEntornoYDelHistorial() {
        assumeTrue("sin bash", bash() != null)
        val nonce = org.nivoshell.penguinshell.core.Nonce.create()
        val n = String(nonce.bytes(), Charsets.US_ASCII)
        val output = runBash(nonce, listOf("env | grep -c _tl_n || true\n", "echo visible\n", " echo oculta\n"))
        val home = output.substringAfterLast("HOME=")
        val hist = File(home, ".bash_history").takeIf { it.isFile }?.readText().orEmpty()
        assertFalse(hist.contains(n)); assertFalse(hist, hist.contains("__tl_n=")); assertFalse(hist.contains("oculta"))
        assertTrue(hist, hist.contains("echo visible"))
        assertTrue(output.contains("\n0\n") || output.contains("0\n"))
        assertFalse(output.contains("__tl_n=$n"))
    }

    @Test fun bashRealFicheroConSaltoYAnsiSeguro() {
        assumeTrue("sin bash", bash() != null)
        val dir = tmp.newFolder("raros")
        File(dir, "a\nb\u001b[31mc").writeText("")
        File(dir, "sub").mkdirs()
        val nonce = org.nivoshell.penguinshell.core.Nonce.create()
        val n = String(nonce.bytes(), Charsets.US_ASCII)
        val output = runBash(nonce, listOf(ShellScripts.completionQuery(TabCompletion.encode("ls ${dir.path}/"))))
        val c = completions(output, n).single()
        val words = TabCompletion.fromBash("ls ${dir.path}/", c, emptyList())
        assertTrue(words.toString(), words.contains("${dir.path}/sub/"))
 // compgen parte en el salto: trozos sin control, solo texto (nunca ESC ni \n).
        assertTrue(words.toString(), words.any { it.contains("[31mc") })
        assertTrue(words.all { w -> w.none { it < ' ' } })
    }
}
