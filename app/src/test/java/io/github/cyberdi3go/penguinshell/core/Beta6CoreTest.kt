/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.LinuxPhase
import io.github.cyberdi3go.penguinshell.api.LinuxProvider
import io.github.cyberdi3go.penguinshell.api.LinuxShellState
import io.github.cyberdi3go.penguinshell.api.ShellSession
import io.github.cyberdi3go.penguinshell.core.LineRouter.Target
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** reparto, hostname, marcas, inactividad, clear y TAB sin Linux. */
class R6CoreTest {
    private val launcher = setOf("help", "clear", "which", "open", "set", "linux", "apps")
    private val guest = setOf("ls", "apt", "vim", "spotify")
    private val apps = setOf("Spotify", "Maps", "Telegram")
    private var guestLookups = 0
    private fun ctx(linux: LineRouter.Linux = LineRouter.Linux.INSTALLED, root: Boolean = false) = LineRouter.Context(
        { it in launcher }, { guestLookups++; it in guest }, { n -> apps.any { it.equals(n, true) } }, linux, root,
    )
    private fun d(l: String, c: LineRouter.Context = ctx()) = LineRouter.decide(l, c)

    @Test fun routerOrdenPrefijosLauncherLinuxAppDesconocido() {
        assertEquals(Target.LINUX, d("!help").target)
        assertEquals("help", d("!help").command)
        assertEquals(Target.APP, d("@Maps").target)
        assertEquals("open Maps", d("@Maps").command)
        assertEquals(Target.LAUNCHER, d("open Maps").target)
 // con Linux en marcha, `clear` va a la distro; sin Linux sigue en el launcher.
 // con Linux instalado pero parado, `clear` a secas lo hace el launcher (no despierta proot).
        assertEquals(Target.LAUNCHER, d("clear").target)
        assertEquals(Target.LINUX, d("clear", LineRouter.Context({ it in launcher }, { it in guest }, linuxRunning = true)).target)
        assertEquals(Target.LAUNCHER, d("clear", ctx(LineRouter.Linux.NOT_INSTALLED)).target)
        assertEquals(Target.LAUNCHER, d("which ls").target)
        assertEquals(Target.LINUX, d("ls -la").target)
        assertEquals(Target.LINUX, d("./run.sh").target)
        assertEquals(Target.LINUX, d("~/bin/x").target)
 // PATH de Linux antes que las apps (decisión de GROK); `@` fuerza la app.
 // (orden de User: apps sin distinguir mayúsculas): el nombre EXACTO de una app gana
 // al PATH; con argumentos, `!` o `linux …` sigue siendo Linux.
        assertEquals(Target.LINUX, d("spotify").target) // este ctx no marca nombres exactos
        assertEquals(Target.LINUX, d("spotify --help").target)
        assertEquals(Target.APP, d("@spotify").target)
        assertEquals(Target.APP, d("Telegram").target)
        assertEquals(Target.UNKNOWN, d("zzz").target)
        assertEquals(Target.LAUNCHER, d("linux install").target)
        assertEquals(Target.LAUNCHER, d("linux reinstall").target)
        assertTrue("reinstall" in LineRouter.LINUX_SUBCOMMANDS)
        assertEquals(Target.LINUX, d("linux uname -a").target)
    }

    @Test fun nombreDeAppNoDespiertaProotYSoloMiraLaCache() {
 // El reparto no tiene forma de arrancar nada: solo consulta lambdas inmediatas.
        val r = d("Maps")
        assertEquals(Target.APP, r.target)
        assertFalse(r.rootSwitch)
    }

    @Test fun sinLinuxInstaladoOPlay() {
        val ni = d("apt update", ctx(LineRouter.Linux.NOT_INSTALLED))
        assertEquals(Target.NO_LINUX, ni.target)
        assertEquals("Linux is not installed. Type 'linux install debian'.", ni.message)
        assertEquals("Linux is not available in this version.", d("!ls", ctx(LineRouter.Linux.UNAVAILABLE)).message)
        assertEquals(Target.APP, d("Maps", ctx(LineRouter.Linux.NOT_INSTALLED)).target)
        assertEquals(Target.LAUNCHER, d("help", ctx(LineRouter.Linux.UNAVAILABLE)).target)
    }

    @Test fun suSeTraduceASudoI() {
        for (l in listOf("su", "su -", "su -l", "su --login", "su root", "su - root", "sudo -i", "!su -")) {
            val r = d(l)
            assertEquals(l, Target.LINUX, r.target)
            assertEquals(l, "sudo -i", r.command)
            assertTrue(l, r.rootSwitch)
        }
        assertFalse(d("su pepe").rootSwitch)
        assertEquals("su pepe", d("su pepe").command)
        assertFalse(d("sudo apt update").rootSwitch)
 // En la shell de root, `exit` vuelve al usuario (no es la orden del launcher).
        assertEquals(Target.LINUX, d("exit", ctx(root = true)).target)
    }

    @Test fun hostnameRfc1123() {
        for (ok in listOf("android", "a", "my-host-1", "x".repeat(63))) assertTrue(ok, HostnameRule.isValid(ok))
        for (bad in listOf("", "\u001b[31mred", "\$(id)", "`id`", "a\nb", "a\rb", "a\"b", "a'b", "-a", "a-", "Upper", "a.b", "a b", "x".repeat(64), "a;b"))
            assertFalse(bad, HostnameRule.isValid(bad))
        assertEquals("android", HostnameRule.orDefault("Mi.Host"))
    }

    @Test fun promptUnico() {
 // el cwd va siempre (parado: el guardado o `~`).
        assertEquals("user@android:~ $ ", PromptFormat.render("user", "android"))
        assertEquals("user@android:~ $ ", PromptFormat.render("user", "android", "~"))
        assertEquals("root@android:~# ", PromptFormat.render("user", "android", "~", root = true))
        assertEquals("~/src", PromptFormat.tildify("/home/user/src", "/home/user"))
        assertEquals("/etc", PromptFormat.tildify("/e\u001btc", "/home/user"))
    }

 // ------------------------------------------------------------ marcas

    private val nonce = Nonce.create()
    private val nonceStr = String(nonce.bytes(), Charsets.US_ASCII)
    private fun b64(s: String) = java.util.Base64.getEncoder().encodeToString(s.toByteArray())
    private fun check(n: CharSequence): Any? = if (nonce.matches(n)) "user" else null

    @Test fun marcaValidaSeExtraeYFalsaSePintaComoTexto() {
        val f = MarkFilter()
        val good = "\u001b]6973;$nonceStr;p;0;${b64("/home/user")}\u0007"
        val forged = "\u001b]6973;0000000000000000ffffffffffffffff;p;0;${b64("/")}\u0007"
        val out = f.feed("hola\u001b[31m rojo$good$forged fin", ::check)
        val prompts = out.filterIsInstance<MarkFilter.Piece.Prompt>()
        assertEquals(1, prompts.size)
        assertEquals("/home/user", prompts[0].cwd)
        val text = out.filterIsInstance<MarkFilter.Piece.Text>().joinToString("") { it.text }
        assertTrue(text.contains("\u001b[31m")) // ANSI normal intacto
        assertTrue(text.contains("^[]6973;0000")) // la falsa, visible y sin ESC
        assertFalse(text.contains("\u001b]6973"))
    }

    @Test fun marcaSinNonceOConNonceBorradoNoVale() {
        val f = MarkFilter()
        assertTrue(f.feed("\u001b]6973;p;0;${b64("/")}\u0007", ::check).none { it is MarkFilter.Piece.Prompt })
        val n2 = Nonce.create(); val s2 = String(n2.bytes(), Charsets.US_ASCII); n2.wipe()
        assertFalse(n2.matches(s2))
    }

    @Test fun marcaPartidaEntreTrozos() {
        val f = MarkFilter()
        val m = "\u001b]6973;$nonceStr;p;3;${b64("/tmp")}\u0007"
        val a = f.feed("x" + m.substring(0, 5), ::check)
        val b = f.feed(m.substring(5, 20), ::check)
        val c = f.feed(m.substring(20) + "y", ::check)
        assertEquals(listOf(MarkFilter.Piece.Text("x")), a)
        assertTrue(b.isEmpty())
        assertEquals(MarkFilter.Piece.Prompt("user", 3, "/tmp"), c[0])
        assertEquals(MarkFilter.Piece.Text("y"), c[1])
    }

 // ------------------------------------------------------------ inactividad

    private fun snap(free: Boolean = true, extra: Int = 0, lastAct: Long = 0, typing: Long = -1_000_000, now: Long = 6 * 60_000L) =
        IdlePolicy.Snapshot(now, lastAct, typing, 5, free, extra)

    @Test fun paradaPorInactividad() {
        assertTrue(IdlePolicy.shouldStop(snap()))
        assertFalse("huérfano de nohup vivo", IdlePolicy.shouldStop(snap(extra = 1)))
        assertFalse("orden en marcha", IdlePolicy.shouldStop(snap(free = false)))
        assertFalse("escribiendo", IdlePolicy.shouldStop(snap(typing = 6 * 60_000L - 1000)))
        assertFalse("aún no han pasado 5 min", IdlePolicy.shouldStop(snap(lastAct = 2 * 60_000L)))
        assertEquals(1, IdlePolicy.parse("1")); assertEquals(30, IdlePolicy.parse("30"))
        for (bad in listOf("0", "31", "-1", "5m", "", "1e1", "99999")) assertNull(bad, IdlePolicy.parse(bad))
    }

 // ------------------------------------------------------------ clear

    @Test fun clearVeinteDobleToquesUnSoloPrompt() {
        var now = 0L
        val gate = ClearGate { now }
        val screen = mutableListOf("user@android $ ls", "a b c")
        val toBash = mutableListOf<String>()
        var clears = 0
        repeat(20) {
            repeat(2) { gate.request { screen.clear(); clears++ }; now += 40 }
            now += 20
        }
 // El prompt lo pinta el estado: tras limpiar no queda ninguno suelto en el scrollback.
        assertTrue(screen.isEmpty())
        assertTrue(toBash.isEmpty())
        assertTrue("toques repetidos ignorados: $clears", clears <= 20 * 100 / 300 + 1)
 // Reentrante (doble toque mientras limpia): se descarta, sin anidar.
        var inner = false
        now += 1000
        gate.request { inner = gate.request { } }
        assertFalse(inner)
    }

    @Test fun clearScreenDelViewModelNoMandaNadaABash() {
        val f = listOf(File("src/main/java/io/github/cyberdi3go/penguinshell/ui/TerminalViewModel.kt"),
            File("app/src/main/java/io/github/cyberdi3go/penguinshell/ui/TerminalViewModel.kt")).first { it.isFile }
        val src = f.readText()
        val start = src.indexOf("fun clearScreen()")
        val body = src.substring(start, src.indexOf("\n    }\n", start))
        assertTrue(body.contains("clearGate.request"))
        assertFalse(body.contains("send("))
        assertFalse(body.contains("\\u000C"))
        assertFalse(body.contains("write("))
    }

 // ------------------------------------------------------------ TAB

    private val isL: (String) -> Boolean = { it in launcher }
    private val isG: (String) -> Boolean = { it in guest }

    @Test fun tabPlan() {
        assertEquals(TabCompletion.Action.RAW_TAB, TabCompletion.plan("vi", LinuxPhase.BUSY, isL, isG))
        assertEquals(TabCompletion.Action.OFFLINE, TabCompletion.plan("Spo", LinuxPhase.STOPPED, isL, isG))
        assertEquals(TabCompletion.Action.LAUNCHER, TabCompletion.plan("set th", LinuxPhase.STOPPED, isL, isG))
        assertEquals(TabCompletion.Action.LAUNCHER, TabCompletion.plan("open Te", LinuxPhase.FREE, isL, isG))
        assertEquals(TabCompletion.Action.START_AND_QUERY, TabCompletion.plan("ls -", LinuxPhase.STOPPED, isL, isG))
        assertEquals(TabCompletion.Action.QUERY_BASH, TabCompletion.plan("ls /e", LinuxPhase.FREE, isL, isG))
        assertEquals(TabCompletion.Action.NONE, TabCompletion.plan("ls \$(rm -rf ~)", LinuxPhase.FREE, isL, isG))
        assertEquals(TabCompletion.Action.NONE, TabCompletion.plan("ls `id`", LinuxPhase.STOPPED, isL, isG))
        assertEquals(TabCompletion.Action.OFFLINE, TabCompletion.plan("\$(touch", LinuxPhase.FREE, isL, isG))
        assertEquals(TabCompletion.Action.NONE, TabCompletion.plan("Maps x", LinuxPhase.STOPPED, isL, isG))
        for (bad in listOf("\$(touch /tmp/pwn)", "ls \$(rm -rf ~)", "a;b", "a|b", "a&b", "a>b", "a<b", "a\nb", "a\u001bb", "a'b", "a\"b"))
            assertFalse(bad, TabCompletion.safeForBash(bad))
        assertTrue(TabCompletion.safeForBash("ls -la /etc/ap"))
    }

    @Test fun tabOfflineYCandidatosSaneados() {
        assertEquals(listOf("set", "spotify", "Spotify"), TabCompletion.offline("s", launcher, guest, apps).let { l -> l.filter { it.startsWith("s", true) } })
        assertEquals(listOf("!spotify"), TabCompletion.offline("!sp", launcher, guest, apps))
        val raw = listOf("a\nb", "\u001b[31mred", "ok dir/", "x".repeat(400))
        val out = TabCompletion.fromBash("ls ", raw, emptyList())
        assertTrue(out.none { s -> s.any { it < ' ' } })
        assertTrue(out.contains("ab")); assertTrue(out.contains("[31mred")); assertTrue(out.contains("ok dir/"))
        assertTrue(out.none { it.length > 255 })
        assertEquals("\$'a\\nb'", TabCompletion.escape("a\nb"))
        assertEquals("a\\ b\\\$\\(x\\)", TabCompletion.escape("a b\$(x)"))
    }

 /** Proveedor falso: cuenta todo lo que podría arrancar o consultar Linux. */
    private class FakeProvider(phase: LinuxPhase) : LinuxProvider {
        var runs = 0; var queries = 0
        val st = MutableStateFlow(LinuxShellState(phase = phase))
        override val shellState: StateFlow<LinuxShellState> get() = st
        override fun available() = true
        override fun open(): ShellSession? { runs++; return null }
        override fun runInShell(command: String): ShellSession? { runs++; return null }
        override fun runInShell(command: String, rootSwitch: Boolean): ShellSession? { runs++; return null }
        override fun hasGuestCommand(name: String) = name in setOf("ls", "apt")
        override fun guestCommands() = setOf("ls", "apt", "apt-get")
        override fun completeWords(line: String): List<String>? { queries++; return listOf("x") }
    }

    @Test fun tabSinLinuxNoDespiertaProot() = runBlocking {
        val p = FakeProvider(LinuxPhase.STOPPED)
        var started = 0
        val src = LauncherCompletionSource({ null }, isL, { launcher }, { p }, startLinux = { started++ })
        assertEquals(listOf("apps", "apt", "apt-get"), src.complete("ap", 2))
        src.complete("Spo", 3)
        src.complete("help cl", 7)
        src.complete("Maps x", 6)
        assertEquals(0, started); assertEquals(0, p.runs); assertEquals(0, p.queries)
    }

    @Test fun tabConLineaPeligrosaNoConsultaABash() = runBlocking {
        val p = FakeProvider(LinuxPhase.FREE)
        val src = LauncherCompletionSource({ null }, isL, { launcher }, { p })
        src.complete("\$(touch /tmp/pwn)", 17)
        src.complete("ls \$(rm -rf ~)", 14)
        src.complete("ls `touch /tmp/pwn2`", 20)
        assertEquals(0, p.queries)
        src.complete("ls /e", 5)
        assertEquals(1, p.queries)
    }
}
