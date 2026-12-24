package org.nivoshell.penguinshell.full.linux

import android.content.Context
import org.nivoshell.penguinshell.core.CommandExtensions
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.CommandsBootstrap
import org.nivoshell.penguinshell.flavor.FullExtension
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class FullLinuxTest {

    private class FakeBackend(override var isInstalled: Boolean = false) : LinuxCommand.Backend {
        override var isBusy = false
        val calls = mutableListOf<String>()
        override fun attach(context: Context) {}
        override fun prepare(mode: LinuxCommand.Mode) { calls += mode.name }
        override fun remove() { calls += "remove"; isInstalled = false }
    }

    private fun CommandResult.text() = lines.joinToString("\n") { it.text }

    @Test fun utf8PartidoEntreLecturas() {
        val d = Utf8Decoder()
        val b = "ñ€😀".toByteArray()
        val out = StringBuilder()
        for (x in b) out.append(d.decode(byteArrayOf(x)))
        assertEquals("ñ€😀", out.toString())
    }

    @Test fun ordenesLinux() {
        val be = FakeBackend()
        val c = LinuxCommand(be)
        val r1 = c.handle(emptyList())
        assertEquals(1, r1.exitCode)
        assertEquals("linux: Debian no está instalado. Escribe 'linux install'.", r1.text())
        assertEquals(CommandResult.Action.OPEN_LINUX, c.handle(listOf("install")).action)
        assertEquals(listOf("INSTALL"), be.calls)
        be.isInstalled = true
        assertEquals("linux: Debian ya está instalado", c.handle(listOf("install")).text())
        assertEquals(CommandResult.Action.OPEN_LINUX, c.handle(emptyList()).action)
        assertEquals("linux: uso: linux [install|setup [profile]|reset|remove|log|red [on|off]|passwd|limits]", c.handle(listOf("foo")).text())
        assertEquals(1, c.handle(listOf("install", "x")).exitCode)
    }

    @Test fun resetYRemovePidenConfirmacion() {
        var now = 0L
        val be = FakeBackend(isInstalled = true)
        val c = LinuxCommand(be) { now }
        assertTrue(c.handle(listOf("remove")).text().contains("otra vez para confirmar"))
        assertTrue(be.calls.isEmpty())
        c.handle(emptyList()) // otra orden en medio anula la confirmación
        be.calls.clear()
        c.handle(listOf("remove"))
        now += LinuxCommand.CONFIRM_MS + 1 // caducada
        assertTrue(c.handle(listOf("remove")).text().contains("otra vez para confirmar"))
        assertEquals("Debian borrado.", c.handle(listOf("remove")).text())
        assertEquals(listOf("remove"), be.calls)
        be.isInstalled = true
        c.handle(listOf("reset"))
        assertEquals(CommandResult.Action.OPEN_LINUX, c.handle(listOf("reset")).action)
        assertEquals(listOf("remove", "RESET"), be.calls)
    }

    @Test fun ocupadoNoLanzaNada() {
        val be = FakeBackend(isInstalled = true).apply { isBusy = true }
        val c = LinuxCommand(be)
        assertEquals("linux: ya hay una sesión de Linux abierta", c.handle(emptyList()).text())
        assertEquals("linux: ocupado, espera a que termine la operación en marcha", c.handle(listOf("install")).text())
        assertTrue(be.calls.isEmpty())
    }

    @Test fun tareaMuestraProgresoYTermina() = runBlocking {
        val ended = CountDownLatch(1)
        val t = TaskSession("linux install", { print("a"); print("b") }, onCancel = {}, onEnded = { ended.countDown() })
        t.start()
        val out = withTimeout(5000) { t.output.toList() }.joinToString("")
        assertEquals("a\nb\n", out)
        assertTrue(ended.await(5, TimeUnit.SECONDS))
        assertFalse(t.isRunning.value)
    }

    @Test fun tareaSeCancelaConCtrlC() = runBlocking {
        val go = CountDownLatch(1)
        var cancels = 0
        val t = TaskSession("linux install", { isCancelled ->
            go.await(5, TimeUnit.SECONDS)
            if (isCancelled()) throw java.io.IOException("cancelled")
        }, onCancel = { cancels++; go.countDown() })
        t.start()
        t.write("\u0003")
        t.close()
        val out = withTimeout(5000) { t.output.toList() }.joinToString("")
        assertEquals("linux install: cancelled\n", out)
        assertEquals(1, cancels)
    }

    @Test fun sesionProotComoShellSession() = runBlocking {
        val toProc = java.io.PipedOutputStream(); val procIn = java.io.PipedInputStream(toProc)
        val fromProc = java.io.PipedOutputStream(); val ourIn = java.io.PipedInputStream(fromProc)
        val done = CountDownLatch(1)
        val sizes = mutableListOf<Pair<Int, Int>>()
        val proc = object : PtyProcess {
            override val input = ourIn
            override val output = toProc
            override fun resize(rows: Int, cols: Int) { sizes += rows to cols }
            override fun waitFor(): Int { done.await(); return 0 }
            override fun signal(sig: Int) { fromProc.close(); done.countDown() }
            override fun close() {}
        }
        val ended = CountDownLatch(1)
        val s = ProotShellSession({ _, _, _ -> proc }, ProotCommand.Spec("p", listOf("p"), emptyList(), "/")) { ended.countDown() }
        s.start(cols = 80, rows = 24)
        assertTrue(s.isRunning.value)
        s.write("ls\n")
        val buf = ByteArray(3); var n = 0
        while (n < 3) n += procIn.read(buf, n, 3 - n)
        assertEquals("ls\n", String(buf))
        s.resize(100, 30)
        assertEquals(listOf(30 to 100), sizes)
        val ñ = "ñ".toByteArray()
        fromProc.write(ñ, 0, 1); fromProc.flush(); Thread.sleep(50)
        fromProc.write(ñ, 1, 1); fromProc.flush(); Thread.sleep(50)
        s.close()
        val out = withTimeout(5000) { s.output.toList() }.joinToString("")
        assertEquals("ñ", out)
        assertTrue(ended.await(5, TimeUnit.SECONDS))
        assertFalse(s.isRunning.value)
    }

    private fun failingProc(msg: String, code: Int) = object : PtyProcess {
        private val bytes = msg.toByteArray()
        override val input = java.io.ByteArrayInputStream(bytes)
        override val output = java.io.ByteArrayOutputStream()
        override fun resize(rows: Int, cols: Int) {}
        override fun waitFor(): Int { Thread.sleep(50); return code }
        override fun signal(sig: Int) {}
        override fun close() {}
    }

    @Test fun prootQueFallaMuestraErrorYCodigo() = runBlocking {
        val proc = object : PtyProcess {
            override val input = java.io.ByteArrayInputStream("proot error: execve(\"/bin/bash\"): Permission denied\n".toByteArray())
            override val output = java.io.ByteArrayOutputStream()
            override fun resize(rows: Int, cols: Int) {}
            override fun waitFor(): Int { Thread.sleep(50); return 255 }
            override fun signal(sig: Int) {}
            override fun close() {}
        }
        val codes = mutableListOf<Int>()
        val s = ProotShellSession({ _, _, _ -> proc }, ProotCommand.Spec("p", listOf("p"), emptyList(), "/"),
            onExitReport = { c, ms, tail -> codes += c; LinuxDiagnostics.exitMessage(c, ms, tail) }) {}
        s.start(cols = 80, rows = 24)
        val out = withTimeout(5000) { s.output.toList() }.joinToString("")
        assertTrue(out, out.contains("Permission denied"))
        assertTrue(out, out.contains("[Linux ha terminado: código de salida 255"))
        assertEquals(listOf(255), codes)
        assertFalse(s.isRunning.value)
    }

    @Test fun ordenLinuxLog() {
        val b = object : LinuxCommand.Backend {
            override fun attach(context: android.content.Context) {}
            override val isInstalled = true
            override val isBusy = false
            override fun prepare(mode: LinuxCommand.Mode) {}
            override fun remove() {}
            var text: String? = null
            override fun log() = text
        }
        val cmd = LinuxCommand(b)
        assertEquals("linux: todavía no hay registro", cmd.handle(listOf("log")).text())
        b.text = "exit code: 255\n"
        assertEquals("exit code: 255", cmd.handle(listOf("log")).text())
    }

    @Test fun extensionRegistraLinux() {
        assertTrue(FullExtension().commands().any { it.name == "linux" })
        val reg = CommandsBootstrap.buildRegistry()
        assertTrue(reg.find("linux") is LinuxCommand)
    }
}
