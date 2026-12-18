/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import io.github.cyberdi3go.penguinshell.api.LinuxEvent
import io.github.cyberdi3go.penguinshell.api.LinuxPhase
import io.github.cyberdi3go.penguinshell.api.LinuxShellState
import io.github.cyberdi3go.penguinshell.core.NotFound
import io.github.cyberdi3go.penguinshell.core.PromptFormat
import io.github.cyberdi3go.penguinshell.ui.linux.LineChunk
import io.github.cyberdi3go.penguinshell.ui.linux.LinuxSessionController
import io.github.cyberdi3go.penguinshell.ui.terminal.PromptSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit

/**
 * arnés de pruebas JVM con la pipeline REAL de Linux: proot x86 parcheado + rootfs Debian,
 * una pty de verdad (puente Python, ver native/tests/pty-bridge.py), [ProotShellSession], [ShellController]
 * y [LinuxSessionController] (quitar ANSI + ensamblar líneas). Lo único que no es el código de producción es
 * [VmScreen], que repite, línea a línea, lo que hace TerminalViewModel con eso (`submit`, `onLinuxOutput`,
 * `onLinuxEvent`) porque el ViewModel necesita Android/Compose.
 */
class BridgePty(private val bridge: File, private val sizeFile: File) : PtyBackend {
    override fun spawn(spec: ProotCommand.Spec, rows: Int, cols: Int): PtyProcess {
        val pb = ProcessBuilder(listOf("python3", bridge.absolutePath, rows.toString(), cols.toString(), spec.cwd, sizeFile.absolutePath, "--") + spec.argv)
        pb.environment().apply { clear(); spec.env.forEach { e -> val i = e.indexOf('='); if (i > 0) put(e.substring(0, i), e.substring(i + 1)) }; put("PATH", "/usr/bin:/bin") }
        pb.redirectError(File("/dev/null"))
        File(sizeFile.path + ".pid").delete(); File(sizeFile.path + ".echo").delete()
        val p = pb.start()
        fun bridgePid(): String {
            val f = File(sizeFile.path + ".pid")
            val end = System.currentTimeMillis() + 5_000
            while (System.currentTimeMillis() < end) { f.takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }; Thread.sleep(10) }
            return "0"
        }
        return object : PtyProcess {
            override val input: InputStream = p.inputStream
            override val output: OutputStream = p.outputStream
            override fun resize(rows: Int, cols: Int) {
                sizeFile.writeText("$rows $cols")
                runCatching { ProcessBuilder("kill", "-USR1", bridgePid()).start().waitFor() }
            }
            override fun waitFor(): Int = p.waitFor()
            override fun signal(sig: Int) { runCatching { ProcessBuilder("kill", "-$sig", bridgePid()).start().waitFor() } }
            override fun close() { runCatching { p.destroy() } }
 /** Eco del termios de la pty, publicado por el puente (como NativePty.echoEnabled). */
            override fun echoEnabled(): Boolean? = runCatching { File(sizeFile.path + ".echo").readText().trim() }.getOrNull()?.let { it == "1" }
        }
    }
}

/** Lo que hace TerminalViewModel con la sesión Linux (submit, onLinuxOutput, onLinuxEvent), sin Compose. */
class VmScreen(private val user: String, private val host: String) {
    enum class Kind { COMMAND, OUTPUT, ERROR, SYSTEM }
    data class Row(val kind: Kind, val text: String)

    val lines: MutableList<Row> = java.util.Collections.synchronizedList(mutableListOf())
    @Volatile var linuxPrompt = ""
    @Volatile var linuxActive = false
    @Volatile var state = LinuxShellState()
    @Volatile var chunks = 0L

    fun promptString(): String {
        val st = state
        val on = linuxActive && st.phase in setOf(LinuxPhase.FREE, LinuxPhase.BUSY, LinuxPhase.STOPPING)
        return PromptFormat.render(st.user ?: user, host, st.cwd, on && st.root)
    }

 /** `TerminalViewModel.submit`: la app pinta `prompt + orden` UNA vez. */
    fun appendCommand(line: String) { lines += Row(Kind.COMMAND, promptString() + line) }

 /** `TerminalViewModel.onLinuxOutput`. */
    fun onOutput(chunk: LineChunk) {
        synchronized(lines) {
            if (chunk.cleared) lines.clear()
            chunk.completed.forEach { lines += Row(Kind.OUTPUT, it) }
            linuxPrompt = chunk.current
            chunks++
        }
    }

    fun onEvent(ev: LinuxEvent) {
        when (ev) {
            is LinuxEvent.QueuedRun -> appendCommand(ev.command)
            is LinuxEvent.Notice -> lines += Row(Kind.SYSTEM, ev.text.trimEnd('\n'))
            is LinuxEvent.Stopped -> lines += Row(Kind.SYSTEM, "Linux stopped.")
            else -> Unit
        }
    }

 /** Orden del motor del launcher con Linux parado (CommandEngine → EngineEvent.Output). */
    fun engineOutput(text: String, error: Boolean) {
        text.split('\n').forEach { lines += Row(if (error) Kind.ERROR else Kind.OUTPUT, it) }
    }

 /** Lo que se ve: el scrollback y, debajo, la línea de órdenes (prompt único + lo tecleado, vacío tras Intro). */
    fun screen(typed: String = ""): List<String> {
        val st = state
        val prompt = PromptSource.resolve(st.user ?: user, host, linuxActive, linuxPrompt, bashIdle = if (linuxActive) st.phase == LinuxPhase.FREE else null,
            root = st.root, cwd = st.cwd)
        val live = if (prompt.plain) prompt.text else prompt.text + typed
        return synchronized(lines) { lines.map { it.text } } + live
    }
}

/** La pila real de Linux gestionado (§23) sobre proot + pty reales. */
class RealStack(
    private val bin: File,
    private val rootfs: File,
    private val tmpDir: File,
    private val bridge: File,
    val user: String = "prueba",
    val host: String = "pixel-dev",
    cols: Int = 80,
    rows: Int = 24,
    private val rootProbe: Boolean = false,
) {
    val screen = VmScreen(user, host)
    private val ticker = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "b7-tick").apply { isDaemon = true } }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sizeFlow = MutableStateFlow(cols to rows)
    private val prefs = LinuxPrefs(File(tmpDir, "prefs").apply { mkdirs() })
    val raw = java.util.Collections.synchronizedList(mutableListOf<String>())

 /** Sin /proc real (la JVM de pruebas no ve el árbol de proot): con [rootProbe] simula que `sudo -i` ya abrió la shell de root. */
    private class FakeProbe(private val rootProbe: Boolean, private val rootPrompt: () -> Boolean) : ProcProbe {
        override fun userBash(prootPid: Int): Int? = if (rootProbe) 1 else null
        override fun extraProcesses(known: Set<Int>): Int = 0
 // /proc de verdad: la shell de root existe cuando sudo ya aceptó la contraseña (salto de línea tras el `password for …: `).
        override fun rootShell(userBash: Int): List<Int>? = if (rootProbe && rootPrompt()) listOf(2) else null
    }

    lateinit var ctrl: ShellController
    lateinit var proot: ProotShellSession
    var session: LinuxSessionController? = null
    private var started = false

    private fun boot() {
        val spec = ProotCommand.build(bin, rootfs, tmpDir, user = user, host = host)
        proot = ProotShellSession(BridgePty(bridge, File(tmpDir, "size")), spec, onChunk = { _, t -> raw += t; ctrl.onRaw(t) },
            emitOutput = false) { ctrl.onExit(0, null) }
        ctrl = ShellController(object : RawShell {
            override val pid: Int get() = proot.pid
            override fun write(text: String) = proot.write(text)
            override fun writeBytes(bytes: ByteArray) = proot.writeBytes(bytes)
            override fun echoEnabled(): Boolean? = proot.echoEnabled()
            override fun resize(cols: Int, rows: Int) = proot.resize(cols, rows)
            override fun close() = proot.close()
        }, FakeProbe(rootProbe) { raw.joinToString("").substringAfter("[sudo] password for ", "").let { it.contains(": \r\n") || it.contains(": \n") } }, prefs, user, { host }, { true }, object : ShellController.Listener {
            override fun onState(state: LinuxShellState) { screen.state = state }
            override fun onEvent(event: LinuxEvent) { screen.onEvent(event) }
        })
        ctrl.resize(sizeFlow.value.first, sizeFlow.value.second)
        ctrl.prestart()
        screen.state = ctrl.state
 // `openLinux`: el controlador de sesión de la UI empieza a leer la salida.
        screen.linuxActive = true
        val c = LinuxSessionController(ctrl, scope, sizeFlow, object : LinuxSessionController.Sink {
            override fun onOutput(chunk: LineChunk) = screen.onOutput(chunk)
            override fun onEnded(lastLine: String?) { lastLine?.let { screen.lines += VmScreen.Row(VmScreen.Kind.OUTPUT, it) }; screen.linuxActive = false }
        })
        session = c
        c.start()
        ticker.scheduleWithFixedDelay({ runCatching { ctrl.tick() } }, 200, 200, TimeUnit.MILLISECONDS)
    }

    private fun startProot() {
        val (c, r) = sizeFlow.value
        proot.start(cols = c, rows = r)
        ctrl.start()
    }

 /** `TerminalViewModel.submit` con una orden de Linux (Intro con la línea de órdenes). */
    fun submit(line: String, rootSwitch: Boolean = false) {
        val first = !started
        if (first) { boot() }
        val echoAt = screen.lines.size
        screen.appendCommand(line)
        ctrl.submit(line, rootSwitch)
        val now = ctrl.state
        screen.state = now
        if (now.phase == LinuxPhase.STARTING && now.queued > 0) {
            synchronized(screen.lines) { if (screen.lines.size > echoAt) screen.lines.removeAt(echoAt) }
        }
        if (first) { started = true; startProot() }
    }

    fun waitFree(timeoutMs: Long = 90_000) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (ctrl.state.phase == LinuxPhase.FREE && ctrl.state.queued == 0) { settle(); if (ctrl.state.phase == LinuxPhase.FREE) return }
            Thread.sleep(50)
        }
        throw AssertionError("la shell no quedó libre: ${ctrl.state}\n" + screen.screen().joinToString("\n") + "\n--- raw (cola)\n" +
            raw.joinToString("").takeLast(1500).replace("\u001b", "<ESC>").replace("\r", "<CR>").replace("\u0007", "<BEL>"))
    }

 /** Espera a que no lleguen más trozos durante [quietMs]. */
    fun settle(quietMs: Long = 400) {
        var last = -1L
        var since = System.currentTimeMillis()
        val end = since + 15_000
        while (System.currentTimeMillis() < end) {
            val n = screen.chunks + raw.size
            if (n != last) { last = n; since = System.currentTimeMillis() }
            else if (System.currentTimeMillis() - since >= quietMs) return
            Thread.sleep(25)
        }
    }

 /** `LinuxProvider.setTerminalSize` (girar la pantalla): el cambio llega al pty y al ensamblador de líneas. */
    fun resize(cols: Int, rows: Int) { sizeFlow.value = cols to rows; ctrl.resize(cols, rows) }

 /** TAB de la UI ([io.github.cyberdi3go.penguinshell.api.LinuxProvider.complete]). */
    fun complete(line: String, cursor: Int = line.length) = ctrl.complete(line, cursor)
    fun complete(word: String, kind: io.github.cyberdi3go.penguinshell.api.Completion.Kind) = ctrl.complete(word, kind)

 /** Ctrl+C de la UI (`LinuxSessionController.interrupt`). */
    fun ctrlC() { session!!.interrupt() }

 /** Teclas crudas de la UI hacia la sesión (`LinuxSessionController.send`). */
    fun sendRaw(text: String) { session!!.send(text) }

 /** Contraseña de la UI (`LinuxSessionController.sendSecret`): bytes + `\n`, se ponen a cero. */
    fun sendSecret(text: String) { session!!.sendSecret(text.toCharArray()) }

 /** Espera a que el termios de la pty tenga ECHO apagado (sudo/read -s esperando). */
    fun waitEchoOff(timeoutMs: Long = 30_000) {
 // readline deja ECHO apagado en su prompt y lo restaura al ejecutar: sin esta espera se vería ese `0` viejo.
        Thread.sleep(700)
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) { if (proot.echoEnabled() == false && ctrl.state.phase == LinuxPhase.BUSY) { Thread.sleep(150); return }; Thread.sleep(50) }
        throw AssertionError("el eco no se apagó: ${ctrl.state}\n" + screen.screen().joinToString("\n"))
    }

    fun close() {
        runCatching { ticker.shutdownNow() }
        runCatching { if (started) ctrl.stop() }
        runCatching { proot.close() }
 // Espera a que muera la sesión (que la siguiente prueba no arranque con restos de esta).
        val end = System.currentTimeMillis() + 5_000
        while (started && System.currentTimeMillis() < end && runCatching { proot.isRunning.value }.getOrDefault(false)) Thread.sleep(50)
        runCatching { scope.cancel() }
    }
}

/**
 * Reproduce bytes REALES de readline (capturas de BUILD, `$TL_PTY_CAPTURAS` o `src/test/resources/pty-capturas`) por
 * [ShellController] + [LinuxSessionController] + [VmScreen], sin proot: determinista y sin red ni rootfs.
 */
class ReplayStack(cols: Int, rows: Int, val user: String = "prueba", val host: String = "pixel-dev") {
    val screen = VmScreen(user, host)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sizeFlow = MutableStateFlow(cols to rows)
    val writes = java.util.Collections.synchronizedList(mutableListOf<String>())
    private val prefs: LinuxPrefs
    val ctrl: ShellController
    val nonce: String

    init {
        val dir = java.nio.file.Files.createTempDirectory("b7replay").toFile().also { d -> Runtime.getRuntime().addShutdownHook(Thread { d.deleteRecursively() }) }
        prefs = LinuxPrefs(dir)
        ctrl = ShellController(object : RawShell {
            override val pid: Int get() = -1
            override fun write(text: String) { writes += text }
            override fun writeBytes(bytes: ByteArray) { writes += String(bytes, Charsets.UTF_8) }
            override fun echoEnabled(): Boolean? = null
            override fun resize(cols: Int, rows: Int) = Unit
            override fun close() = Unit
        }, object : ProcProbe {
            override fun userBash(prootPid: Int): Int? = 1
            override fun extraProcesses(known: Set<Int>): Int = 0
            override fun rootShell(userBash: Int): List<Int>? = listOf(2)
        }, prefs, user, { host }, { true }, object : ShellController.Listener {
            override fun onState(state: LinuxShellState) { screen.state = state }
            override fun onEvent(event: LinuxEvent) { screen.onEvent(event) }
        })
        ctrl.resize(cols, rows)
        ctrl.prestart()
        screen.linuxActive = true
        LinuxSessionController(ctrl, scope, sizeFlow, object : LinuxSessionController.Sink {
            override fun onOutput(chunk: LineChunk) = screen.onOutput(chunk)
            override fun onEnded(lastLine: String?) { screen.linuxActive = false }
        }).start()
        ctrl.start()
        nonce = Regex("__tl_n=([0-9a-f]+)").find(writes.first())!!.groupValues[1]
 // Primera marca (arranque): la shell queda libre (PS1 vacío: el prompt lo pinta la app).
        feed(mark("p;0") + "\u001b[?2004h")
    }

    fun mark(body: String) = "\u001b]6973;$nonce;$body;L2hvbWUvcHJ1ZWJh\u0007"

 /** Bytes de una captura de BUILD (PS1 vacío, como la app): el nonce de BUILD (16 hex) se cambia por el de esta sesión. */
    fun feedCapture(bin: ByteArray, chunk: Int = 7) {
        val t = String(bin, Charsets.ISO_8859_1).replace(Regex("\u001b\\]6973;[0-9a-f]{16};"), "\u001b]6973;$nonce;")
        feed(String(t.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8), chunk)
    }

 /** `TerminalViewModel.submit` con la shell libre: la app pinta `prompt + orden` y la manda a bash. */
    fun submit(line: String, rootSwitch: Boolean = false) { screen.appendCommand(line); ctrl.submit(line, rootSwitch); screen.state = ctrl.state }

 /** Alimenta de a trozos pequeños (como lee la pty), para probar cortes en mitad de una secuencia. */
    fun feed(text: String, chunk: Int = 7) { text.chunked(chunk).forEach { ctrl.onRaw(it) }; settle() }

    fun settle(quietMs: Long = 250) {
        var last = -1L; var since = System.currentTimeMillis(); val end = since + 10_000
        while (System.currentTimeMillis() < end) {
            val n = screen.chunks
            if (n != last) { last = n; since = System.currentTimeMillis() } else if (System.currentTimeMillis() - since >= quietMs) return
            Thread.sleep(20)
        }
    }

    fun close() { runCatching { scope.cancel() } }
}
