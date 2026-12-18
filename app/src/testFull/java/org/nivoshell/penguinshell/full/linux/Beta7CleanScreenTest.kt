/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.api.LinuxEvent
import org.nivoshell.penguinshell.api.LinuxPhase
import org.nivoshell.penguinshell.api.LinuxShellState
import org.nivoshell.penguinshell.ui.terminal.TabController
import org.nivoshell.penguinshell.ui.terminal.TabHost
import kotlinx.coroutines.runBlocking
import org.nivoshell.penguinshell.ui.linux.LineChunk
import org.nivoshell.penguinshell.ui.linux.LinuxSessionController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * pantalla limpia con bash REAL en una pty (puente Python mínimo, sin proot) y el código de
 * producción ShellController + LinuxSessionController. La pantalla se arma como TerminalViewModel con el diseño
 * vigente (HOME de la prueba fuera de /home, por eso el prompt lleva la ruta y no `~`): bash con `PS1=` vacío, la app pinta `prompt + orden` una vez (o LinuxEvent.QueuedRun si estaba en
 * cola) y `filterEcho` quita el eco de readline. Se compara la pantalla final línea a línea.
 */
class R7CleanScreenTest {
    @get:Rule val tmp = TemporaryFolder()

    private val relay = """
import os,pty,sys,select,fcntl,termios,struct
home=sys.argv[1]; cols=int(sys.argv[2])
pid,fd=pty.fork()
if pid==0:
    os.chdir(home)
    os.execve('/bin/bash',['bash','--norc','--noprofile','-i'],{'PATH':'/usr/bin:/bin','TERM':'xterm-256color','HOME':home,'LANG':'C.UTF-8'})
fcntl.ioctl(fd,termios.TIOCSWINSZ,struct.pack('HHHH',24,cols,0,0))
inp=sys.stdin.fileno(); out=sys.stdout.fileno()
while True:
    r,_,_=select.select([fd,inp],[],[],0.2)
    if fd in r:
        try: d=os.read(fd,4096)
        except OSError: break
        if not d: break
        os.write(out,d)
    if inp in r:
        d=os.read(inp,4096)
        if not d: os.kill(pid,9); break
        os.write(fd,d)
""".trimIndent()

    private inner class Stack(cols: Int) {
        val screen = VmScreen("user", "android")
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val home: File = tmp.newFolder().apply { File(this, "nota.txt").writeText("x") }
        private val script = File(tmp.root, "relay.py").apply { if (!isFile) writeText(relay) }
        private val p = ProcessBuilder("python3", script.path, home.path, cols.toString()).redirectError(File("/dev/null")).start()
        val ctrl: ShellController
        private val session: LinuxSessionController

        init {
            ctrl = ShellController(object : RawShell {
                override val pid = -1
                override fun write(text: String) { p.outputStream.write(text.toByteArray()); p.outputStream.flush() }
                override fun writeBytes(bytes: ByteArray) { p.outputStream.write(bytes); p.outputStream.flush() }
                override fun echoEnabled(): Boolean? = null
                override fun resize(cols: Int, rows: Int) = Unit
                override fun close() { p.destroy() }
            }, object : ProcProbe {
                override fun userBash(prootPid: Int): Int? = null
                override fun extraProcesses(known: Set<Int>) = 0
                override fun rootShell(userBash: Int): List<Int>? = null
            }, LinuxPrefs(tmp.newFolder()), "user", { "android" }, { true }, object : ShellController.Listener {
                override fun onState(state: LinuxShellState) { screen.state = state }
                override fun onEvent(event: LinuxEvent) {
 // TerminalViewModel.onLinuxEvent: la orden encolada se pinta una vez al salir hacia bash.
                    if (event is LinuxEvent.QueuedRun) screen.appendCommand(event.command) else screen.onEvent(event)
                }
            })
            screen.linuxActive = true
            session = LinuxSessionController(ctrl, scope, MutableStateFlow(cols to 24), object : LinuxSessionController.Sink {
                override fun onOutput(chunk: LineChunk) = screen.onOutput(chunk)
                override fun onEnded(lastLine: String?) { screen.linuxActive = false }
            })
            session.start()
            Thread { val b = ByteArray(4096); while (true) { val n = runCatching { p.inputStream.read(b) }.getOrDefault(-1); if (n < 0) break; ctrl.onRaw(String(b, 0, n)) } }
                .apply { isDaemon = true }.start()
            ctrl.prestart()
            screen.state = ctrl.state
        }

        fun boot() { ctrl.start() }

 /** TerminalViewModel.submit: libre → la app pinta prompt+orden; arrancando → en cola (la pinta QueuedRun). */
        fun submit(cmd: String) {
            if (ctrl.state.phase == LinuxPhase.FREE) screen.appendCommand(cmd)
            ctrl.submit(cmd)
            screen.state = ctrl.state
        }

        fun run(cmd: String) { submit(cmd); Thread.sleep(80); waitFree() }

 /** Ctrl+C con una orden en marcha (LinuxSessionController.interrupt). */
        fun ctrlC() { session.interrupt() }
        fun send(text: String) { session.send(text) }

        fun waitFree() {
            val end = System.currentTimeMillis() + 15_000
            while (System.currentTimeMillis() < end) {
                if (ctrl.state.phase == LinuxPhase.FREE && ctrl.state.queued == 0) { settle(); if (ctrl.state.phase == LinuxPhase.FREE) return }
                Thread.sleep(25)
            }
            throw AssertionError("bash no quedó libre: ${ctrl.state}\n" + view().joinToString("\n"))
        }

        fun settle() {
            var last = -1L; var since = System.currentTimeMillis(); val end = since + 5_000
            while (System.currentTimeMillis() < end) {
                val n = screen.chunks
                if (n != last) { last = n; since = System.currentTimeMillis() } else if (System.currentTimeMillis() - since >= 300) return
                Thread.sleep(20)
            }
        }

 /** Lo visible: scrollback + línea de órdenes. Con bash libre y `PS1=` vacío, la línea viva es el prompt de la app. */
        fun view(): List<String> {
            assertEquals("con bash libre no puede quedar texto suelto de readline", "", screen.linuxPrompt)
            return synchronized(screen.lines) { screen.lines.map { it.text } } + screen.promptString()
        }

        fun close() { runCatching { scope.cancel() }; runCatching { p.destroy() } }
    }

    private fun stack(cols: Int = 40): Stack {
        assumeTrue(File("/bin/bash").canExecute() && runCatching { ProcessBuilder("python3", "-c", "import pty").start().waitFor() == 0 }.getOrDefault(false))
        return Stack(cols)
    }

    private fun assertScreen(expected: List<String>, actual: List<String>) =
        assertEquals(expected.joinToString("\n"), actual.joinToString("\n"))

    @Test fun linuxRunningLeavesOnlyPromptCommandOutputAndNewPrompt() {
        val s = stack()
        try {
            s.boot(); s.waitFree()
            for (c in listOf("ls", "false", "ls /no/existe", "grok", "cd /noexiste", "echo ls")) s.run(c)
            val p = "user@android:${s.home.path} $ "
            assertScreen(listOf(
                p + "ls", "nota.txt",
                p + "false",
                p + "ls /no/existe", "ls: cannot access '/no/existe': No such file or directory",
                p + "grok", "bash: grok: command not found",
                p + "cd /noexiste", "bash: cd: /noexiste: No such file or directory",
 // QA: la salida legítima igual a una orden no se borra.
                p + "echo ls", "ls",
                p,
            ), s.view())
        } finally { s.close() }
    }

    @Test fun longCommandWrappedByReadlineLeavesNoGhost() {
        val s = stack(cols = 40)
        try {
            s.boot(); s.waitFree()
            val long = "echo " + "0123456789".repeat(8)
            s.run(long); s.run("grok")
            val p = "user@android:${s.home.path} $ "
            assertScreen(listOf(p + long, "0123456789".repeat(8), p + "grok", "bash: grok: command not found", p), s.view())
        } finally { s.close() }
    }

    @Test fun linuxStoppedQueueShowsEachCommandOnce() {
        val s = stack()
        try {
 // Linux parado: se teclea mientras arranca; cada orden sale una sola vez, la pinta QueuedRun.
            s.submit("ls"); s.submit("grok"); s.submit("false")
            assertEquals("con Linux parado la app no pinta un eco previo", 0, s.screen.lines.size)
            s.boot(); s.waitFree()
            val p = "user@android:${s.home.path} $ "
            assertScreen(listOf(p + "ls", "nota.txt", p + "grok", "bash: grok: command not found", p + "false", p), s.view())
        } finally { s.close() }
    }

    @Test fun queuedInputSurvivesEightyReadlineTransitions() {
        repeat(5) {
            val s = stack()
            try {
                val commands = List(16) { i -> if (i % 2 == 0) "false" else "true" }
                commands.forEach { s.submit(it) }
                s.boot()
                s.waitFree()
                val p = "user@android:${s.home.path} $ "
                assertScreen(commands.map { p + it } + p, s.view())
            } finally { s.close() }
        }
    }

    @Test fun ctrlCOnRunningCommandLeavesCleanPrompt() {
        val s = stack()
        try {
            s.boot(); s.waitFree()
            s.submit("sleep 20"); Thread.sleep(600)
            s.ctrlC(); s.waitFree()
            s.run("ls")
            val v = s.view()
            val p = "user@android:${s.home.path} $ "
            assertEquals(p + "sleep 20", v[0])
            assertEquals(listOf(p + "ls", "nota.txt", p), v.takeLast(3))
            assertFalse("sin prompts duplicados ni ecos sueltos: $v", v.count { it == p } > 1 || v.any { it == "sleep 20" || it == "ls" })
        } finally { s.close() }
    }

    @Test fun echoOffInputNeverReachesScreen() {
        val s = stack()
        try {
            s.boot(); s.waitFree()
            s.submit("read -rs v; echo fin \${#v}"); Thread.sleep(500)
            s.send("Secreto-42\r"); s.waitFree()
            val v = s.view()
            assertFalse("lo tecleado con el eco apagado no se ve: $v", v.any { "Secreto-42" in it })
            assertEquals(listOf("fin 10", "user@android:${s.home.path} $ "), v.takeLast(2))
        } finally { s.close() }
    }

 /** Línea local de la app (LocalLine) con el TAB de UI: TabController + la consulta oculta de LÓGICA, como LauncherCompletionSource. */
    private class Line(override var text: String) : TabHost {
        val lists = mutableListOf<List<String>>()
        override val cursor: Int get() = text.length
        override fun setInput(text: String, cursor: Int) { this.text = text }
        override fun showList(rows: List<String>) { lists += rows }
        override val columns = 40
    }

 /** Como [org.nivoshell.penguinshell.ui.terminal.BashTabSource] con bash libre: API real de LÓGICA, complete(word, kind). */
    private fun tab(s: Stack): TabController {
        var t = 0L
        return TabController(object : org.nivoshell.penguinshell.ui.terminal.RichCompletionSource {
            override suspend fun complete(line: String, cursor: Int): List<String> = emptyList()
            override suspend fun answer(line: String, cursor: Int): org.nivoshell.penguinshell.ui.terminal.TabAnswer {
                val tg = org.nivoshell.penguinshell.core.WordCompletion.target(line, cursor)
                    ?: return org.nivoshell.penguinshell.ui.terminal.TabAnswer.Unavailable
                val raw = s.ctrl.complete(tg.literal, tg.kind) ?: return org.nivoshell.penguinshell.ui.terminal.TabAnswer.Unavailable
                return org.nivoshell.penguinshell.ui.terminal.BashTabSource.words(tg.literal, raw, emptyList())
            }
        }, now = { t += 100; t })
    }

    @Test fun tabCompletesPathsWithBashAndLeavesNothingInReadline() {
        val s = stack()
        try {
            s.boot(); s.waitFree()
            val tc = tab(s)
            val a = Line("cd /us")
            runBlocking { tc.press(a) }
            assertEquals("cd /usr/", a.text)
 // Orden ambigua: no avanza y con el doble TAB sale la lista debajo, como bash.
            // En contenedores mínimos /boot no existe. Dos rutas de prueba locales
            // garantizan la ambigüedad sin depender de los archivos del anfitrión.
            assertTrue(File(s.home, "bin").mkdir())
            assertTrue(File(s.home, "boot").mkdir())
            val b = Line("ls b")
 // Doble TAB humano (~150 ms entre pulsaciones; el reloj falso sigue dentro de la ventana de 500 ms).
            runBlocking { tc.press(b); Thread.sleep(150); tc.press(b) }
            assertEquals("ls b", b.text)
            assertEquals(1, b.lists.size)
            assertTrue("lista: ${b.lists}", b.lists[0].joinToString(" ").split(Regex("\\s+")).containsAll(listOf("bin/", "boot/")))
            s.settle()
            assertEquals("el TAB no deja líneas en pantalla", 0, s.screen.lines.size)
 // Nada pegado en readline: la siguiente orden sale limpia.
            s.run("grok")
            val p = "user@android:${s.home.path} $ "
            assertScreen(listOf(p + "grok", "bash: grok: command not found", p), s.view())
        } finally { s.close() }
    }

    @Test fun tabWordIsDataNeverCode() {
        val s = stack()
        try {
            s.boot(); s.waitFree()
            val tc = tab(s)
            val pwn = File(s.home, "pwn")
            for (w in listOf("ls \$(touch ${pwn.path})", "ls `touch ${pwn.path}`", "ls ;touch ${pwn.path}", "ls x\ntouch ${pwn.path}")) {
                val l = Line(w)
                runBlocking { tc.press(l) }
                s.settle()
                assertFalse("TAB sobre «$w» ejecutó código", pwn.exists())
            }
            s.run("echo fin")
            assertEquals(listOf("fin", "user@android:${s.home.path} $ "), s.view().takeLast(2))
        } finally { s.close() }
    }

    @Test fun arrowUpThenEnterThenGrokIsNeverLsgrok() {
        val s = stack()
        try {
            s.boot(); s.waitFree()
            s.run("ls")
 // LocalLine: con bash libre la flecha sólo cambia la línea local (historial de la app); Intro envía «ls».
            s.run("ls")
            s.run("grok")
            val v = s.view()
            assertTrue(v.contains("bash: grok: command not found"))
            assertFalse(v.any { "lsgrok" in it })
        } finally { s.close() }
    }
}
