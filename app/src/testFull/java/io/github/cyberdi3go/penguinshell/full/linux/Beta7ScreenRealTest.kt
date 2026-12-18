/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import io.github.cyberdi3go.penguinshell.api.Completion
import io.github.cyberdi3go.penguinshell.core.LineRouter
import io.github.cyberdi3go.penguinshell.core.NotFound
import io.github.cyberdi3go.penguinshell.core.SessionSnapshot
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * -d (§24.9): pantalla limpia y TAB con la pila REAL (proot x86 + Debian + pty de verdad) y el código de
 * producción (ShellController + LinuxSessionController). La pantalla es el espejo de TerminalViewModel
 * ([VmScreen]). Se comparan líneas exactas contra una referencia escrita a mano.
 */
class R7ScreenRealTest {
    companion object {
        private val proot = File("/tmp/b7/proot-x86/proot")
        private val loader = File("/tmp/b7/proot-x86/loader")
        private val base = File("/tmp/b7/offer/rootfs")
        const val PW = "Clave-De-Prueba-77"
        private var dir: File? = null
        private var bridgeFile: File? = null
        private val ready: Boolean by lazy { init() }

        private fun init(): Boolean {
            var d: File? = File(System.getProperty("user.dir")).absoluteFile
            while (d != null && bridgeFile == null) { bridgeFile = File(d, "native/tests/pty-bridge.py").takeIf { it.isFile }; d = d.parentFile }
            if (!proot.canExecute() || !base.isDirectory || bridgeFile == null) return false
            if (runCatching { ProcessBuilder("python3", "--version").start().waitFor() == 0 }.getOrDefault(false).not()) return false
            val t = Files.createTempDirectory("b7real").toFile().also { dir = it }
            val rootfs = File(t, "rootfs")
            if (ProcessBuilder("cp", "-a", base.absolutePath, rootfs.absolutePath).start().waitFor() != 0) return false
            val bin = File(t, "bin").apply { mkdirs() }
            Files.copy(proot.toPath(), File(bin, "libproot.so").toPath(), StandardCopyOption.REPLACE_EXISTING)
            Files.copy(loader.toPath(), File(bin, "libproot-loader.so").toPath(), StandardCopyOption.REPLACE_EXISTING)
            File(bin, "libproot.so").setExecutable(true); File(bin, "libproot-loader.so").setExecutable(true)
            File(rootfs, "home/prueba/a.txt").writeText("a"); File(rootfs, "home/prueba/b.txt").writeText("b")
 // Contraseña conocida para `sudo -i`.
            val shadow = File(rootfs, "etc/shadow")
            val lines = shadow.readLines().map { l ->
                if (l.startsWith("prueba:")) l.split(':').toMutableList().also { it[1] = Sha512Crypt.hash(PW.toByteArray(), "salsalsalsalsalt") }.joinToString(":") else l
            }
            GuestAccounts.writeAtomic(shadow, lines, "rw-------")
 // Archivos para el TAB (en /tmp del invitado).
            val cf = File(rootfs, "tmp/cf").apply { mkdirs() }
            File(cf, "My Dir").mkdirs(); File(cf, "My Dir/x y").writeText("")
            File(cf, "a\$b").writeText(""); File(cf, "semi;colon").writeText(""); File(cf, "q\"u'o\\e").writeText("")
            File(cf, "nl\nx").writeText("")
            File(rootfs, "tmp/many").apply { mkdirs(); for (i in 100..349) File(this, "f$i").writeText("") }
            return true
        }

        @AfterClass @JvmStatic fun cleanup() { dir?.let { runCatching { ProcessBuilder("rm", "-rf", it.absolutePath).start().waitFor() } } }
    }

    private val rootfs: File get() = File(dir!!, "rootfs")
    private val history: File get() = File(rootfs, "home/prueba/.bash_history")
    private val p = "prueba@pixel-dev:~ \$ "
    private var n = 0

    private fun stack(cols: Int = 80, rows: Int = 24, root: Boolean = false): RealStack {
        assumeTrue("falta proot x86 / rootfs / python3", ready)
        return RealStack(File(dir!!, "bin"), rootfs, File(dir!!, "ptmp${n++}").apply { mkdirs() }, bridgeFile!!, cols = cols, rows = rows, rootProbe = root)
    }

    private fun RealStack.run(cmd: String) { submit(cmd); waitFree() }
    private fun RealStack.view(): List<String> = screen.screen()
    private fun same(expected: List<String>, actual: List<String>) = assertEquals(expected.joinToString("\n"), actual.joinToString("\n"))
    private fun histLines(): List<String> = if (history.isFile) history.readLines() else emptyList()

 // ------------------------------------------------------------------ pantalla limpia

    @Test fun startedCommandsLeaveOnlyPromptOutputAndNewPrompt() {
        for (cols in listOf(80, 40)) {
            val st = stack(cols = cols, rows = 24)
            try {
                for (c in listOf("ls", "false", "ls /noexiste", "cd /noexiste", "foo123", "grok", "echo ls")) st.run(c)
                same(listOf(
                    p + "ls", "a.txt  b.txt",
                    p + "false",
                    p + "ls /noexiste", "ls: cannot access '/noexiste': No such file or directory",
                    p + "cd /noexiste", "bash: cd: /noexiste: No such file or directory",
                    p + "foo123", "bash: foo123: command not found",
                    p + "grok", "bash: grok: command not found",
 // QA: una salida legítima igual a una orden NO se borra.
                    p + "echo ls", "ls",
                    p,
                ), st.view())
            } finally { st.close() }
        }
    }

    @Test fun lineWiderThanScreenAt40ColumnsAndAfterRotation() {
        val st = stack(cols = 40, rows = 20)
        try {
            val long = "echo " + "0123456789".repeat(10)
            st.run(long); st.run("grok")
            st.resize(97, 31); st.settle()
            st.run("ls"); st.run("cd /noexiste")
            st.resize(40, 20); st.settle()
            st.run(long)
            same(listOf(
                p + long, "0123456789".repeat(10),
                p + "grok", "bash: grok: command not found",
                p + "ls", "a.txt  b.txt",
                p + "cd /noexiste", "bash: cd: /noexiste: No such file or directory",
                p + long, "0123456789".repeat(10),
                p,
            ), st.view())
        } finally { st.close() }
    }

    @Test fun startupQueueShowsEachCommandOnceInOrder() {
        val st = stack()
        try {
            st.submit("ls"); st.submit("ls"); st.submit("foo123"); st.submit("echo ls")
            assertEquals("arrancando, la app no pinta eco previo", 0, st.screen.lines.size)
            st.waitFree()
            same(listOf(p + "ls", "a.txt  b.txt", p + "ls", "a.txt  b.txt", p + "foo123", "bash: foo123: command not found", p + "echo ls", "ls", p), st.view())
        } finally { st.close() }
    }

    @Test fun ctrlCLeavesCleanPromptAndTheShellKeepsWorking() {
        val st = stack()
        try {
            st.run("ls")
            st.submit("sleep 30"); Thread.sleep(1500)
            st.ctrlC(); st.waitFree()
            st.run("echo x")
            st.run("ls")
            same(listOf(p + "ls", "a.txt  b.txt", p + "sleep 30", "^C", p + "echo x", "x", p + "ls", "a.txt  b.txt", p), st.view())
        } finally { st.close() }
    }

    @Test fun stoppedEngineWritesPromptAndCommandOnce() {
 // Linux parado: no hay bash; solo la app pinta (VmScreen = TerminalViewModel.submit + EngineEvent.Output).
        val ctx = LineRouter.Context(isLauncherCommand = { it == "help" || it == "open" }, hasGuestCommand = { false })
        val s = VmScreen("prueba", "pixel-dev")
        for (name in listOf("grok", "foo123")) {
            assertEquals(LineRouter.Target.UNKNOWN, LineRouter.decide(name, ctx).target)
            s.appendCommand(name)
            s.engineOutput(NotFound.line(name), error = true)
        }
        same(listOf(p + "grok", "bash: grok: command not found", p + "foo123", "bash: foo123: command not found", p), s.screen())
        assertEquals(127, NotFound.CODE)
    }

 // ------------------------------------------------------------------ teclas crudas pendientes (lsgrok)

    private fun rawThenGrok(keys: String, cols: Int = 80) {
        val st = stack(cols = cols)
        try {
            st.run("ls")
            st.sendRaw(keys); Thread.sleep(400)
            st.run("grok")
            val v = st.view()
            same(listOf(p + "ls", "a.txt  b.txt", p + "grok", "bash: grok: command not found", p), v)
            assertFalse("nunca `lsgrok`: $v", v.any { "lsgrok" in it })
        } finally { st.close() }
    }

    @Test fun arrowUpThenGrokNeverRunsLsgrok() = rawThenGrok("\u001b[A")
    @Test fun arrowUpAt40ColumnsThenGrok() = rawThenGrok("\u001b[A", 40)
    @Test fun ctrlWThenGrok() = rawThenGrok("abc def\u0017")
    @Test fun backspaceThenGrok() = rawThenGrok("xyz\u007f\u007f")
    @Test fun ctrlRSearchThenGrok() = rawThenGrok("\u0012")
    @Test fun ctrlRWithTextThenGrok() = rawThenGrok("\u0012ls")
    @Test fun rawTabThenGrok() = rawThenGrok("\t")
    @Test fun typedTextWithoutEnterThenGrok() = rawThenGrok("ls -l")

 // ------------------------------------------------------------------ eco apagado

    @Test fun noEchoReadSNothingTypedAppearsAnywhere() {
        val st = stack()
        try {
            st.run("ls")
            st.submit("read -s v"); st.waitEchoOff()
            st.sendSecret(PW)
            st.waitFree()
            st.run("echo fin \${#v}")
            val v = st.view()
            val snap = String(SessionSnapshot.encode(SessionSnapshot.Data("/home/prueba", synchronized(st.screen.lines) {
                st.screen.lines.map { SessionSnapshot.Line(if (it.kind == VmScreen.Kind.COMMAND) "Command" else "Output", "", it.text) }
            })))
            assertFalse("pantalla: $v", v.any { PW in it })
            assertFalse("scrollback/session.v1", PW in snap)
            assertFalse("bytes del pty", st.raw.joinToString("").contains(PW))
            assertFalse("historial de bash", histLines().any { PW in it })
            assertEquals(listOf("fin ${PW.length}", p), v.takeLast(2))
            assertEquals(p + "read -s v", v[v.indexOf(p + "read -s v")])
        } finally { st.close() }
    }

    @Test fun sudoPasswordNeverAppearsAndRootExitIsClean() {
        val st = stack(root = true)
        try {
            st.run("ls")
            st.submit("sudo -i", rootSwitch = true); st.waitEchoOff()
            st.sendSecret(PW)
            val end = System.currentTimeMillis() + 60_000
            while (System.currentTimeMillis() < end && !(st.ctrl.isRoot && st.ctrl.state.phase == io.github.cyberdi3go.penguinshell.api.LinuxPhase.FREE)) Thread.sleep(100)
            st.settle()
            assertTrue("shell de root: ${st.ctrl.state}\n" + st.view().joinToString("\n"), st.ctrl.isRoot)
            val rp = st.screen.promptString()
            assertTrue(rp, rp.startsWith("root@"))
            st.run("id -u")
            st.run("exit")
            val v = st.view()
            assertFalse("sin el prompt propio de root: $v", v.any { "bash-" in it || "#  " in it })
            assertFalse(v.any { PW in it }); assertFalse(st.raw.joinToString("").contains(PW)); assertFalse(histLines().any { PW in it })
            same(listOf(p + "ls", "a.txt  b.txt", p + "sudo -i", "[sudo] password for prueba: ", rp + "id -u", "0", rp + "exit", "logout", p), v)
        } finally { st.close() }
    }

 // ------------------------------------------------------------------ TAB

    private fun cands(c: Completion?): List<String> { assertNotNull(c); return c!!.candidates }

    @Test fun tabCdUsrGivesUsrSlashAndNothingStaysInReadline() {
        val st = stack()
        try {
            st.run("ls")
            val before = st.view()
            val c = st.complete("cd /us")!!
            assertEquals(listOf("/usr/"), c.candidates)
            assertTrue(c.unique && c.isDirectory); assertEquals("/usr/", c.insert); assertEquals(3, c.start); assertEquals(6, c.end)
            st.settle()
            same(before, st.view())            // nada en pantalla
            st.run("echo ok")                   // nada pegado en readline
            same(listOf(p + "ls", "a.txt  b.txt", p + "echo ok", "ok", p), st.view())
        } finally { st.close() }
    }

    @Test fun tabAmbiguousListsAndLeavesReadlineClean() {
        val st = stack()
        try {
            st.run("ls")
            val c2 = st.complete("ls")!!
            assertTrue(c2.candidates.containsAll(listOf("ls", "lsblk")))
            assertEquals("ls", c2.commonPrefix); assertFalse(c2.unique); assertEquals("ls", c2.insert)
            assertTrue(c2.candidates.none { it.startsWith("__tl_") })
            st.run("grok")
            same(listOf(p + "ls", "a.txt  b.txt", p + "grok", "bash: grok: command not found", p), st.view())
        } finally { st.close() }
    }

    @Test fun tabSpacesTildeAndEscapes() {
        val st = stack()
        try {
            st.run("ls")
            assertEquals(listOf("/tmp/cf/My\\ Dir/"), cands(st.complete("ls /tmp/cf/My")))
            assertEquals(listOf("/tmp/cf/My\\ Dir/"), cands(st.complete("ls '/tmp/cf/My D'")))
            assertEquals(listOf("/tmp/cf/My\\ Dir/"), cands(st.complete("ls \"/tmp/cf/My D\"")))
            val file = st.complete("ls /tmp/cf/My\\ Dir/")!!
            assertEquals(listOf("/tmp/cf/My\\ Dir/x\\ y"), file.candidates); assertEquals("/tmp/cf/My\\ Dir/x\\ y ", file.insert)
            assertEquals(listOf("/tmp/cf/a\\\$b"), cands(st.complete("ls /tmp/cf/a")))
            assertEquals(listOf("/tmp/cf/semi\\;colon"), cands(st.complete("ls /tmp/cf/se")))
            assertEquals(listOf("/tmp/cf/q\\\"u\\'o\\\\e"), cands(st.complete("ls /tmp/cf/q")))
            assertEquals(listOf("~/a.txt"), cands(st.complete("cat ~/a")))
            val home = st.complete("ls ~/")!!
            assertTrue(home.candidates.containsAll(listOf("~/a.txt", "~/b.txt"))); assertEquals("~/", home.commonPrefix)
            assertEquals(listOf("~/"), cands(st.complete("ls ~")).ifEmpty { listOf("~/") })
 // Lo escapado se puede ejecutar tal cual: bash lo entiende.
            st.run("ls /tmp/cf/My\\ Dir/x\\ y /tmp/cf/a\\\$b")
            assertTrue(st.view().any { it.contains("/tmp/cf/My Dir/x y") })
 // Un nombre con salto de línea no produce caracteres de control.
            assertTrue(st.complete("ls /tmp/cf/nl")?.candidates.orEmpty().all { c -> c.none { it < ' ' } })
        } finally { st.close() }
    }

    @Test fun tabInjectionNeverExecutesAnything() {
        val st = stack()
        try {
            st.run("ls")
            val bad = listOf("ls \$(touch /tmp/pwn1)", "ls `touch /tmp/pwn2`", "ls /tmp/cf/\"\$(touch /tmp/pwn3)", "ls a\nb", "ls a;touch /tmp/pwn4",
                "ls '/tmp/cf/x\$(touch /tmp/pwn5)", "ls '/tmp/cf/\$(touch /tmp/pwn6)'", "ls \\\$\\(touch\\ /tmp/pwn7\\)", "ls a'b\"c;touch /tmp/pwn8",
                "ls /tmp/cf/\$HOME", "echo \$(touch /tmp/pwn9)")
            for (l in bad) {
                val c = st.complete(l)
                assertTrue("$l → $c", c == null || c.candidates.isEmpty() || c.candidates.all { cc -> cc.none { it < ' ' } })
            }
            for (i in 1..9) assertFalse("pwn$i se ejecutó", File(rootfs, "tmp/pwn$i").exists())
            st.run("echo ok")
            same(listOf(p + "ls", "a.txt  b.txt", p + "echo ok", "ok", p), st.view())
        } finally { st.close() }
    }

    @Test fun tabLeavesHistoryAndExitStatusUntouched() {
        val st = stack()
        try {
            st.run("ls")
            val h0 = histLines()
            st.run("false")
            for (l in listOf("cd /us", "ls", "cat ~/a", "ls /tmp/cf/My")) st.complete(l)
            st.run("echo \$?")
            val v = st.view()
            assertEquals("el TAB no cambia \$?", listOf(p + "echo \$?", "1", p), v.takeLast(3))
            assertEquals(h0 + listOf("false", "echo \$?"), histLines())
            assertTrue(histLines().none { "__tl_" in it })
        } finally { st.close() }
    }

    @Test fun tabTruncatesAtTheCapAndWarns() {
        val st = stack()
        try {
            st.run("ls")
            val c = st.complete("ls /tmp/many/f")!!
            assertTrue(c.truncated); assertEquals(Completion.MAX - 1, c.candidates.size)
            val few = st.complete("ls /tmp/many/f10")!!
            assertFalse(few.truncated); assertEquals(10, few.candidates.size)
        } finally { st.close() }
    }

    @Test fun doubleTabAndBackToBackQueriesNeverReturnNullNorLeaveResidue() {
        val st = stack()
        try {
            st.run("ls")
            val before = st.view()
            val h0 = histLines()
 // Sin pausa, seguidas.
            repeat(5) { assertEquals(listOf("/usr/"), cands(st.complete("cd /us"))) }
            assertEquals(listOf("/usr/"), st.complete("/us", Completion.Kind.PATH))
            assertTrue(st.complete("ls", Completion.Kind.COMMAND)!!.containsAll(listOf("ls", "lsblk")))
 // Doble TAB simultáneo (dos hilos a la vez): ninguno devuelve null.
            repeat(4) {
                val res = java.util.Collections.synchronizedList(mutableListOf<Completion?>())
                val ts = List(2) { Thread { res += st.complete("cd /us") } }
                ts.forEach { it.start() }; ts.forEach { it.join(10_000) }
                assertEquals(2, res.size)
                res.forEach { assertEquals(listOf("/usr/"), cands(it)) }
            }
            st.settle()
            same(before, st.view())             // nada en pantalla
            st.run("grok")                      // nada pegado en readline
            same(before.dropLast(1) + listOf(p + "grok", "bash: grok: command not found", p), st.view())
            assertEquals(h0 + listOf("grok"), histLines())
        } finally { st.close() }
    }

    @Test fun tabOnlyWithFreeShell() {
        val st = stack()
        try {
            st.run("ls")
            st.submit("sleep 30"); Thread.sleep(800)
            assertNull("con una orden en marcha no se usa", st.complete("cd /us"))
            st.ctrlC(); st.waitFree()
            assertEquals(listOf("/usr/"), cands(st.complete("cd /us")))
        } finally { st.close() }
    }

    @Test fun completeWordKindTreatsTheWordAsDataAfterDoubleDash() {
        val st = stack()
        try {
            st.run("ls")
            val h0 = histLines()
            assertEquals(listOf("/usr/"), st.complete("/us", Completion.Kind.PATH))
            assertTrue(st.complete("ls", Completion.Kind.COMMAND)!!.containsAll(listOf("ls", "lsblk")))
            assertEquals(listOf("/tmp/cf/My Dir/"), st.complete("/tmp/cf/My", Completion.Kind.PATH))   // sin escapar: el escapado es de quien inserta
            assertEquals(listOf("~/a.txt"), st.complete("~/a", Completion.Kind.PATH))
 // Una palabra que empieza por `-` no es una opción de compgen: va tras `--`.
            assertEquals(emptyList<String>(), st.complete("-f", Completion.Kind.COMMAND))
 // Inyección: la palabra es un dato, jamás se evalúa.
            val evil = listOf("\$(touch /tmp/pwnA)", "`touch /tmp/pwnB`", "x;touch /tmp/pwnC", "x\ntouch /tmp/pwnD", "';touch /tmp/pwnE;'", "\"; touch /tmp/pwnF; \"",
                "x' ; touch /tmp/pwnG #", "\$'\\n'touch /tmp/pwnH", "x\n; id")
            for (w in evil) for (k in Completion.Kind.values()) assertEquals("$w/$k", emptyList<String>(), st.complete(w, k))
            for (c in "ABCDEFGH") assertFalse("pwn$c se ejecutó", File(rootfs, "tmp/pwn$c").exists())
            st.run("echo ok")
            same(listOf(p + "ls", "a.txt  b.txt", p + "echo ok", "ok", p), st.view())
            assertEquals(h0 + "echo ok", histLines())
        } finally { st.close() }
    }
}
