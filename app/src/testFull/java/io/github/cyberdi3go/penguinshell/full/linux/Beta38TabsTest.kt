package io.github.cyberdi3go.penguinshell.full.linux

import android.content.Context
import io.github.cyberdi3go.penguinshell.commands.TabCommand
import io.github.cyberdi3go.penguinshell.core.CommandResult
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

/** candado por rootfs con pestañas + BAJAs de la revisión */
class R38TabsTest {
    @get:Rule val tmp = TemporaryFolder()

    @Before fun reset() = ProotGate.resetForTest()
    @After fun after() = ProotGate.resetForTest()

    @Test fun variasPestanasEnElMismoRootfsSinCandadoExclusivo() {
        val r = tmp.newFolder("rootfs")
        val a = Any(); val b = Any()
        assertTrue(ProotGate.tryAcquireTab(r, a))
        assertTrue(ProotGate.tryAcquireTab(r, b))
        assertEquals(2, ProotGate.tabCount(r))
        assertTrue(ProotGate.isHeld(r))
        assertFalse(ProotGate.exclusiveHeld(r))
        ProotGate.releaseTab(r, a); ProotGate.releaseTab(r, b)
        assertEquals(0, ProotGate.tabCount(r))
        assertFalse(ProotGate.isHeld(r))
    }

    @Test fun instalarOBorrarNoEntraConPestanasAbiertas() {
        val r = tmp.newFolder("rootfs")
        val tab = Any()
        assertTrue(ProotGate.tryAcquireTab(r, tab))
        assertFalse("install/reset/remove no con pestañas", ProotGate.tryAcquire(r, Any()))
 // La sesión principal sí (allowTabs) y, una vez marcada compartible, convive con más pestañas.
        val main = Any()
        assertTrue(ProotGate.tryAcquire(r, main, allowTabs = true))
        assertFalse("mientras repara/instala, ninguna pestaña nueva", ProotGate.tryAcquireTab(r, Any()))
        ProotGate.markShareable(main)
        assertTrue(ProotGate.tryAcquireTab(r, Any()))
        ProotGate.release(r, main)
        assertTrue(ProotGate.exclusiveHeld(r).not())
    }

    @Test fun sinPestanasElCandadoExclusivoEsElDeSiempre() {
        val r = tmp.newFolder("rootfs")
        val op = Any()
        assertTrue(ProotGate.tryAcquire(r, op))
        assertFalse(ProotGate.tryAcquire(r, Any()))
        assertFalse(ProotGate.tryAcquireTab(r, Any()))
        ProotGate.release(r, op)
        assertTrue(ProotGate.tryAcquireTab(r, Any()))
    }

    @Test fun startSequenceNoReparaConPestanasVivas() {
        val src = File("src/full/java/io/github/cyberdi3go/penguinshell/full/linux/ExtrasInstall.kt").readText()
        assertTrue(src.contains("allowTabs = true"))
        assertTrue(src.contains("ProotGate.tabCount(rootfs) == 0"))
        assertTrue(src.contains("ProotGate.markShareable(owner)"))
    }

 // --- BAJA 1: /mnt/shared solo si es un directorio real bajo la carpeta externa de la app ---
    @Test fun carpetaCompartidaRealSeMonta() {
        val base = tmp.newFolder("ext")
        val dir = File(base, "shared").apply { mkdirs() }
        assertTrue(ProotCommand.safeSharedDir(base, dir))
    }

    @Test fun carpetaCompartidaSymlinkNoSeMonta() {
        val base = tmp.newFolder("ext")
        val outside = tmp.newFolder("data-de-la-app")
        val link = File(base, "shared")
        Files.createSymbolicLink(link.toPath(), outside.toPath())
        assertFalse(ProotCommand.safeSharedDir(base, link))
    }

    @Test fun carpetaCompartidaFueraDeLaBaseNoSeMonta() {
        val base = tmp.newFolder("ext")
        val other = tmp.newFolder("otra")
        assertFalse(ProotCommand.safeSharedDir(base, other))
        assertFalse(ProotCommand.safeSharedDir(base, base))
        assertFalse(ProotCommand.safeSharedDir(base, File(base, "no-existe")))
        val file = File(base, "fichero").apply { writeText("x") }
        assertFalse(ProotCommand.safeSharedDir(base, file))
    }

    @Test fun fullLinuxUsaLaComprobacion() {
        val src = File("src/full/java/io/github/cyberdi3go/penguinshell/full/linux/FullLinux.kt").readText()
        assertTrue(src.contains("ProotCommand.safeSharedDir(base, it)"))
        assertTrue(src.contains("NOFOLLOW_LINKS"))
    }

 // --- linux install/reset/remove esperan con pestañas ---
    private class Backend(override val openTabs: Int) : LinuxCommand.Backend {
        override var isInstalled = true
        override var isBusy = false
        val calls = mutableListOf<String>()
        override fun attach(context: Context) {}
        override fun prepare(mode: LinuxCommand.Mode) { calls += mode.name }
        override fun remove() { calls += "remove" }
    }

    private fun CommandResult.text() = lines.joinToString("\n") { it.text }

    @Test fun ordenesQueTocanElRootfsEsperanConPestanas() {
        val be = Backend(openTabs = 2)
        val c = LinuxCommand(be)
        for (sub in listOf("install", "reset", "remove")) {
            val r = c.handle(listOf(sub))
            assertEquals(1, r.exitCode)
            assertEquals("linux: close the other tabs first ('tab list', 'tab close <n>').", r.text())
        }
        assertTrue(be.calls.isEmpty())
 // Sin pestañas, como siempre (abrir Linux no se bloquea).
        assertEquals(CommandResult.Action.OPEN_LINUX, LinuxCommand(Backend(0)).handle(emptyList()).action)
        assertEquals(CommandResult.Action.OPEN_LINUX, c.handle(emptyList()).action)
    }

    @Test fun tabEnLaAyuda() {
        val t = TabCommand()
        assertEquals("tab", t.name)
        assertTrue(t.manual.contains("tab new"))
        assertTrue(t.manual.contains("tab close [n]"))
    }
}
