package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.commands.TabCommand
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** pestañas y servicio / huérfanos / reposo / pasos de la revisión */
class R39TabsTest {
    private val root = Files.createTempDirectory("b39").toFile()
    private val proc = File(root, "proc").apply { mkdirs() }
    private val linux = File(root, "linux").apply { mkdirs() }
    private val cache = File(root, "cache").apply { mkdirs() }
    @After fun tearDown() { root.deleteRecursively() }

    private fun p(pid: Int, ppid: Int, name: String = "x", uid: Int = 10123, state: Char = 'S') {
        val d = File(proc, "$pid").apply { mkdirs() }
        File(d, "status").writeText("Name:\t$name\nState:\t$state (x)\nPPid:\t$ppid\nUid:\t$uid\t$uid\t$uid\t$uid\n")
        File(d, "cmdline").writeBytes("/bin/$name\u0000".toByteArray())
        File(d, "stat").writeText("$pid ($name) $state $ppid $pid $pid 0 -1 0")
    }

    private fun src(rel: String) = File("src/$rel").readText()
    private fun fullLinux() = src("full/java/org/nivoshell/penguinshell/full/linux/FullLinux.kt")

 // ---------------------------------------------------------------- MEDIA 1: servicio
    @Test fun elServicioNoSePuedePararConPestanas() {
        assertFalse(LinuxService.mayStop(1))
        assertFalse(LinuxService.mayStop(3))
        assertTrue(LinuxService.mayStop(0))
        assertFalse("con algo vivo no se hace stopSelf", LinuxService.shouldStopSelf(true))
        assertTrue(LinuxService.shouldStopSelf(false))
        assertNull(LinuxService.contentText(0, true))
        assertNull(LinuxService.contentText(0, false))
        assertEquals("2 pestañas", LinuxService.contentText(1, true))
        assertEquals("2 pestañas", LinuxService.contentText(2, false))
        assertEquals("4 pestañas", LinuxService.contentText(3, true))
    }

    @Test fun aliveCuentaLasPestanasYElServicioLoUsa() {
        val f = fullLinux()
        assertTrue(f.contains("val alive: Boolean get() = isBusy || tabInfo.isNotEmpty()"))
        val svc = src("full/java/org/nivoshell/penguinshell/full/linux/LinuxService.kt")
        assertTrue(svc.contains("shouldStopSelf(FullLinux.alive)"))
        assertTrue(svc.contains("if (!mayStop(FullLinux.tabCount())) return"))
        assertTrue(svc.contains("contentText(FullLinux.tabCount(), FullLinux.mainRunning())"))
    }

 // ---------------------------------------------------------------- MEDIA 2: marca y huérfanos
    private fun life(vararg tmps: File) = SessionLife(linux, { tmps.toList() }, 10123, 50, ProcScan(proc)) { _, _ -> }

    @Test fun marcaMientrasHayPrincipalOPestanas() {
        val l = life()
        assertNull(l.begin(othersLive = false))
        assertTrue(LinuxRecovery.wasUnclean(linux))
 // termina la principal pero queda una pestaña: la marca sigue
        l.end(anyLive = true)
        assertTrue(LinuxRecovery.wasUnclean(linux))
 // termina la última: se borra
        l.end(anyLive = false)
        assertFalse(LinuxRecovery.wasUnclean(linux))
    }

    @Test fun arranqueEnFrioTrasCierreSucioLimpiaHuerfanosYTemporalesDeTodas() {
        p(50, 700); p(60, 1, "nano"); p(61, 1, "sleep", uid = 10999); p(62, 60)
        val main = File(cache, "proot-tmp").apply { mkdirs() }; File(main, "a").writeText("1")
        val t2 = File(cache, "proot-tmp-tab2").apply { mkdirs() }; File(t2, "b").writeText("1")
        LinuxRecovery.markRunning(linux)
        val killed = mutableListOf<Int>()
        val l = SessionLife(linux, { listOf(main) + ProotCommand.allTabTmpDirs(cache) }, 10123, 50, ProcScan(proc)) { pid, _ -> killed += pid }
        assertEquals(LinuxRecovery.NOTICE, l.begin(othersLive = false))
        assertEquals(listOf(60), killed)
        assertTrue(main.listFiles()!!.isEmpty())
        assertTrue(t2.listFiles()!!.isEmpty())
        assertTrue(LinuxRecovery.wasUnclean(linux))
    }

    @Test fun conOtraSesionVivaNoSeLimpiaNiSeMataNada() {
        p(60, 1, "nano")
        val tmp = File(cache, "proot-tmp-tab3").apply { mkdirs() }; File(tmp, "x").writeText("1")
        LinuxRecovery.markRunning(linux)
        val killed = mutableListOf<Int>()
        val l = SessionLife(linux, { listOf(tmp) }, 10123, 50, ProcScan(proc)) { pid, _ -> killed += pid }
        assertNull(l.begin(othersLive = true))
        assertTrue(killed.isEmpty())
        assertTrue(File(tmp, "x").exists())
    }

    @Test fun fullLinuxUsaSessionLifeEnAbrirYTerminar() {
        val f = fullLinux()
        assertTrue(f.contains("sessionLife(c, inst).begin(live)"))
        assertTrue(f.contains("sessionLife(c, inst).begin(false)"))
        assertTrue(f.contains("sessionLife(c, inst).end(live)"))
        assertFalse("ended() ya no marca parada con pestañas vivas", f.contains("LinuxRecovery.markStopped(it.distroDir)"))
    }

 // ---------------------------------------------------------------- BAJA 4: passwd
    private class Be(override val openTabs: Int) : LinuxCommand.Backend {
        override var isInstalled = true
        override var isBusy = false
        var passwdCalls = 0
        override fun attach(context: android.content.Context) {}
        override fun prepare(mode: LinuxCommand.Mode) {}
        override fun remove() {}
        override fun startPasswd(): String? { passwdCalls++; return null }
    }

    @Test fun passwdNoConPestanas() {
        assertTrue("passwd" in LinuxCommand.TAB_BLOCKED)
        val b = Be(openTabs = 2)
        val r = LinuxCommand(b).handle(listOf("passwd"))
        assertEquals(1, r.exitCode)
        assertEquals("linux: cierra antes las otras pestañas ('tab list', 'tab close <n>').", r.lines.joinToString { it.text })
        assertEquals(0, b.passwdCalls)
        val ok = Be(openTabs = 0)
        LinuxCommand(ok).handle(listOf("passwd"))
        assertEquals(1, ok.passwdCalls)
    }

    @Test fun linuxStoppedCuentaPestanas() {
        assertTrue(fullLinux().contains("!backupRunning && tabInfo.isEmpty() && !addingPrograms }"))
    }

 // ---------------------------------------------------------------- BAJA 5: proot-tmp por pestaña
    @Test fun cadaPestanaTieneSuTemporal() {
        val a = ProotCommand.tabTmpDir(cache, 2); val b = ProotCommand.tabTmpDir(cache, 3)
        assertNotEquals(a, b)
        assertNotEquals(ProotCommand.tmpDir(cache), a)
        a.mkdirs(); b.mkdirs()
        assertEquals(setOf(a.name, b.name), ProotCommand.allTabTmpDirs(cache).map { it.name }.toSet())
 // limpiar la de una no toca la otra ni la principal
        File(b, "k").writeText("1"); File(ProotCommand.tmpDir(cache).apply { mkdirs() }, "m").writeText("1"); File(a, "z").writeText("1")
        LinuxRecovery.cleanTmp(a)
        assertTrue(File(b, "k").exists()); assertTrue(File(ProotCommand.tmpDir(cache), "m").exists())
        assertTrue(fullLinux().contains("ProotCommand.tabTmpDir(c.cacheDir, slot)"))
        val spec = ProotCommand.build(File("/n"), File("/r"), a, user = "user")
        assertTrue(spec.env.any { it == "PROOT_TMP_DIR=" + a.absolutePath })
    }

 // ---------------------------------------------------------------- reposo de pestañas
    @Test fun reposoDeUnaPestana() {
        val min = 60_000L
 // 5 min sin teclear ni salida, bash ociosa y sin hijos → se cierra
        assertTrue(TabIdle.shouldClose(10 * min, 0, 0, 5, true))
 // actividad reciente (salida o teclas)
        assertFalse(TabIdle.shouldClose(10 * min, 0, 8 * min, 5, true))
        assertFalse(TabIdle.shouldClose(10 * min, 8 * min, 0, 5, true))
 // aún escribiendo (margen de 10 s)
        assertFalse(TabIdle.shouldClose(10 * min, 10 * min - 5_000, 0, 5, true))
 // con procesos o sin saberlo, nunca
        assertFalse(TabIdle.shouldClose(10 * min, 0, 0, 5, false))
 // respeta los minutos configurados (1..30)
        assertTrue(TabIdle.shouldClose(2 * min, 0, 0, 1, true))
        assertFalse(TabIdle.shouldClose(2 * min, 0, 0, 30, true))
    }

    @Test fun pestanaOciosaSoloConBashYSinProcesosBajoProot() {
        p(50, 700)
        p(100, 50, "proot")
        assertFalse("sin bash todavía: no se sabe", ProcScan(proc).tabIdle(100))
        p(101, 100, "bash")
        assertTrue(ProcScan(proc).tabIdle(100))
        p(102, 101, "sleep")                      // hijo de bash
        assertFalse(ProcScan(proc).tabIdle(100))
        File(proc, "102/status").writeText("Name:\tsleep\nState:\tZ (zombie)\nPPid:\t101\nUid:\t10123\t10123\t10123\t10123\n")
        assertTrue("un zombi no cuenta", ProcScan(proc).tabIdle(100))
        p(103, 101, "vim", state = 'T')           // trabajo parado (Ctrl+Z)
        assertFalse(ProcScan(proc).tabIdle(100))
        File(proc, "103").deleteRecursively()
        p(104, 102, "x")                          // nieto bajo un zombi: sigue bajo proot
        assertFalse(ProcScan(proc).tabIdle(100))
        assertFalse(ProcScan(proc).tabIdle(-1))
    }

    @Test fun elBarridoCierraEnSilencioYEstaCableado() {
        val f = fullLinux()
        assertTrue(f.contains("internal fun sweepIdleTabs("))
        assertTrue(f.contains("TabIdle.mayClose(now, info.lastInput, info.lastOutput, minutes, true, info.slot, watch)"))
        assertTrue(f.contains("if (scan.tabIdle(pid)) runCatching { session.close() }"))
        assertTrue(f.contains("startTabTicker(c)"))
        assertTrue("sin tabs el ticker se para", f.contains("if (tabInfo.isEmpty()) stopTabTicker()"))
        val sess = src("full/java/org/nivoshell/penguinshell/full/linux/Sessions.kt")
        assertTrue(sess.contains("onInput?.invoke()"))
    }

    @Test fun tabEnLaAyudaSigue() {
        assertTrue(TabCommand().manual.contains("tab new"))
    }
}
