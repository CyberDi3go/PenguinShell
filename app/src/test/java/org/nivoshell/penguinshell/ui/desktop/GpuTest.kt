// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class GpuTest {
    @get:Rule val temporary = TemporaryFolder()

    /** Stands in for libpsgpu.so. It receives the same two paths. */
    private fun program(body: String) = temporary.newFile().apply { writeText("#!/bin/sh\n$body\n"); setExecutable(true) }.path
    private fun <T> LinkedBlockingQueue<T>.next(): T? = poll(10, TimeUnit.SECONDS)
    private fun until(what: () -> Boolean): Boolean {
        repeat(200) { if (what()) return true; Thread.sleep(25) }
        return false
    }

    @Test fun findsTheNameOfTheChipInsideWhatDriversSay() {
        assertEquals("Xclipse 920", GpuState.chip("ANGLE (Samsung Xclipse 920) on Vulkan 1.1.179"))
        assertEquals("Adreno 730", GpuState.chip("Adreno (TM) 730"))
        assertEquals("Adreno 730", GpuState.chip("ANGLE (Qualcomm, Vulkan 1.3.128 (Adreno (TM) 730 (0x43030001)), Qualcomm-512)"))
        assertEquals("Mali-G78 MC14", GpuState.chip("Mali-G78 MC14"))
        assertEquals("el chip del móvil", GpuState.chip("Something else"))
    }

    @Test fun onlyAChipThatDidWorkCanFail() {
        val ready = GpuState.read("ready Adreno (TM) 730 | OpenGL ES 3.2", GpuState.Starting)
        assertEquals(GpuState.Ready("Adreno 730"), ready)
        assertEquals(GpuState.Off(false), GpuState.read("off sin EGL", GpuState.Starting))
        assertEquals(GpuState.Off(true), GpuState.read("off el controlador ha fallado", ready!!))
        assertNull(GpuState.read("", ready))
        assertNull(GpuState.read("readiness", ready))
    }

    @Test fun takesOrdersAndEndsWithItsInput() {
        val folder = temporary.newFolder()
        val told = LinkedBlockingQueue<GpuState>()
        val service = GpuService(program("""echo "ready Adreno (TM) 730 | 3.2"; cat > "${'$'}2"; echo "off cerrado"; : > "${'$'}1""""), folder) { state, _ -> told.add(state) }
        assertEquals(GpuState.Ready("Adreno 730"), told.next())
        assertTrue(service.alive)
        service.offer(false); service.offer(true)
        assertTrue(until { File(folder, "ready").run { isFile && readText() == "01" } })
        service.close()
        assertFalse(service.alive)
        assertTrue(until { File(folder, "socket").exists() })
        assertNull("a normal end is not a failure", told.poll(200, TimeUnit.MILLISECONDS))
        service.offer(true)
    }

    @Test fun aProgramThatDiesOrNeverStartsLeavesTheProcessor() {
        val folder = temporary.newFolder()
        val told = LinkedBlockingQueue<GpuState>()
        GpuService(program("exit 1"), folder) { state, _ -> told.add(state) }
        assertEquals(GpuState.Off(false), told.next())
        GpuService(program("echo 'ready Mali-G78 | 3.2'; exit 1"), folder) { state, _ -> told.add(state) }
        assertEquals(GpuState.Ready("Mali-G78"), told.next())
        assertEquals(GpuState.Off(true), told.next())
        val missing = GpuService(File(folder, "missing").path, folder) { state, _ -> told.add(state) }
        assertEquals(GpuState.Off(false), told.next())
        assertFalse(missing.alive)
    }

    @Test fun thePanelSaysWhoDraws() {
        assertTrue("Adreno 730" in gpuDetail(true, GpuState.Ready("Adreno 730")))
        assertEquals(6, setOf(gpuDetail(false, GpuState.None), gpuDetail(true, GpuState.None), gpuDetail(true, GpuState.Starting),
            gpuDetail(true, GpuState.Ready("x")), gpuDetail(true, GpuState.Off(true)), gpuDetail(true, GpuState.Off(false))).size)
    }
}
