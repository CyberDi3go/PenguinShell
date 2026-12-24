package org.nivoshell.penguinshell.full.linux

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GuestProcTest {
    @get:Rule val tmp = TemporaryFolder()
    private var up = 1_000_000L

    private fun file(root: File, path: String, text: String) = File(root, path).apply { parentFile!!.mkdirs(); writeText(text) }
    private fun process(proc: File, pid: Int, user: Long, system: Long, core: Int) =
        file(proc, "$pid/stat", "$pid (un (raro) nombre) S 1 1 1 0 -1 0 0 0 0 0 $user $system " + "0 ".repeat(23) + "$core 0 0\n")
    private fun meter(proc: File, cpu: File, cores: Int = 2) = ProcMeter(proc, cpu, cores, { up }, { 1_700_000_000_000 + up })
    private fun row(m: ProcMeter, name: String) = m.stat().lines().first { it.startsWith("$name ") }.split(Regex(" +")).drop(1).map { it.toLong() }

    @Test fun sinSueñoDeNucleosMideLosProcesosPropios() {
        val proc = tmp.newFolder(); val cpu = tmp.newFolder()
        process(proc, 10, 100, 20, 1)
        val m = meter(proc, cpu)
        assertFalse(m.wholePhone)
        m.sample()
        assertEquals(listOf(100L, 20L), listOf(row(m, "cpu1")[0], row(m, "cpu1")[2]))
        up += 1_000; process(proc, 10, 150, 45, 1); m.sample()
        val r = row(m, "cpu1")
        assertEquals("75 % de un segundo", listOf(150L, 0L, 45L), r.take(3))
        assertEquals("el total siempre es el tiempo encendido", up / 10, r.sum())
        assertEquals(up / 10, row(m, "cpu0").sum())
        assertEquals("0.75", m.loadavg().substringBefore(' '))
        assertEquals("1001.00", m.uptime().substringBefore(' '))
        assertTrue(m.stat().contains("btime 1700000000\n"))
    }

    @Test fun conElSueñoDeLosNucleosMideTodoElMovil() {
        val proc = tmp.newFolder(); val cpu = tmp.newFolder()
        fun nap(core: Int, us: Long, times: Long) {
            file(cpu, "cpu$core/cpuidle/state0/time", "$us\n"); file(cpu, "cpu$core/cpuidle/state0/usage", "$times\n")
        }
        nap(0, 900_000_000, 10); nap(1, 500_000_000, 10)
        val m = meter(proc, cpu)
        assertTrue(m.wholePhone)
        m.sample()
        assertEquals(10_000L, row(m, "cpu0")[0])
        up += 1_000; nap(0, 900_400_000, 15); m.sample()
        assertEquals("60 % ocupado", 10_060L, row(m, "cpu0")[0])
        assertEquals("dormido todo el rato, sin despertar", 50_100L, row(m, "cpu1")[3])
        // Un sueño más largo que el intervalo no puede dar tiempo negativo.
        up += 1_000; nap(1, 503_000_000, 11); m.sample()
        assertEquals(up / 10, row(m, "cpu1").sum())
    }

    @Test fun escribeSobreElMismoFicheroSinRestos() {
        val dir = tmp.newFolder(); val m = meter(tmp.newFolder(), tmp.newFolder())
        val stat = File(dir, "stat").apply { writeText("x".repeat(5_000)) }
        val key = java.nio.file.Files.readAttributes(stat.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java).fileKey()
        m.write(dir)
        assertEquals(m.stat(), stat.readText())
        assertEquals(key, java.nio.file.Files.readAttributes(stat.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java).fileKey())
        assertTrue(File(dir, "version").readText().startsWith("Linux version "))
        assertEquals(listOf("-b", "${dir.path}/stat:/proc/stat"), GuestProc.binds(dir, listOf("stat", "otro")))
    }

    @Test fun soloSustituyeLoQueNoSePuedeLeer() {
        val proc = tmp.newFolder()
        file(proc, "stat", "cpu 1\n"); file(proc, "version", "Linux\n")
        assertEquals(listOf("uptime", "loadavg"), GuestProc.hidden(proc))
    }
}
