package io.github.cyberdi3go.penguinshell.full.linux

import io.github.cyberdi3go.penguinshell.core.IdlePolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** no cerrar la pestaña visible en primer plano; temporales reales bajo cacheDir. */
class R40TabsTest {
    private val root = Files.createTempDirectory("b40").toFile()
    @After fun tearDown() { root.deleteRecursively() }

    private val min = 60_000L
    private fun idle() = Triple(10 * min, 0L, 0L) // now, lastInput, lastOutput: 10 min ociosa
    private fun may(slot: Int, watch: TabIdle.Watch, now: Long = 10 * min, lastIn: Long = 0, lastOut: Long = 0, minutes: Int = 5, shell: Boolean = true) =
        TabIdle.mayClose(now, lastIn, lastOut, minutes, shell, slot, watch)

    @Test fun enPrimerPlanoNoSeCierraLaVisible() {
        val (now, a, b) = idle()
        val lookingAt2 = TabIdle.Watch(foreground = true, visibleSlot = 2, backgroundedAt = null)
        assertFalse("la que se mira, aunque lleve 10 min sin teclear (man, log)", may(2, lookingAt2, now, a, b))
        assertTrue("una de fondo sí, si está ociosa", may(3, lookingAt2, now, a, b))
        val onMain = TabIdle.Watch(foreground = true, visibleSlot = null, backgroundedAt = null)
        assertTrue("en la principal, las extra de fondo sí", may(2, onMain, now, a, b))
        assertFalse("sin bash ociosa, ninguna", may(3, lookingAt2, now, a, b, shell = false))
 // actividad reciente en una de fondo: no
        assertFalse(may(3, lookingAt2, now, lastIn = 0, lastOut = 8 * min))
    }

    @Test fun enSegundoPlanoSoloCuandoLaAppLlevaElPlazoFuera() {
        val now = 10 * min
 // acaba de irse: ni la visible ni las otras (aún no ha pasado el plazo de la APP)
        val justLeft = TabIdle.Watch(foreground = false, visibleSlot = 2, backgroundedAt = now - 30_000L)
        assertFalse(may(2, justLeft, now))
        assertFalse(may(3, justLeft, now))
 // lleva 5 min fuera: todas las ociosas (incluida la que se miraba)
        val longAway = TabIdle.Watch(foreground = false, visibleSlot = 2, backgroundedAt = now - 5 * min)
        assertTrue(may(2, longAway, now))
        assertTrue(may(3, longAway, now))
 // la app lleva el plazo, pero esa pestaña tuvo salida hace un minuto: no
        assertFalse(may(3, longAway, now, lastIn = 0, lastOut = now - min))
 // sin marca de cuándo se fue: no se cierra (no se adivina)
        assertFalse(may(2, TabIdle.Watch(false, 2, null), now))
 // respeta los minutos configurados
        val away2 = TabIdle.Watch(false, 2, now - 2 * min)
        assertTrue(may(2, away2, now, minutes = 1))
        assertFalse(may(2, away2, now, minutes = 30))
        assertEquals(5, IdlePolicy.DEFAULT_MINUTES)
    }

 // ---------------------------------------------------------------- BAJA: temporales
    @Test fun temporalesSymlinkOFueraDeCacheNoSeListanNiSeVacian() {
        val cache = File(root, "cache").apply { mkdirs() }
        val outside = File(root, "fuera").apply { mkdirs(); File(this, "secreto").writeText("keep") }
        val real = File(cache, "proot-tmp-tab2").apply { mkdirs(); File(this, "x").writeText("1") }
        val link = File(cache, "proot-tmp-tab3")
        Files.createSymbolicLink(link.toPath(), outside.toPath())
        val nested = File(cache, "sub/proot-tmp-tab4").apply { mkdirs(); File(this, "z").writeText("1") }
        val file = File(cache, "proot-tmp-tab5").apply { writeText("no dir") }

        assertTrue(ProotCommand.safeTmpDir(cache, real))
        assertFalse("symlink", ProotCommand.safeTmpDir(cache, link))
        assertFalse("fuera", ProotCommand.safeTmpDir(cache, outside))
        assertFalse("anidada", ProotCommand.safeTmpDir(cache, nested))
        assertFalse("fichero", ProotCommand.safeTmpDir(cache, file))
        assertFalse(ProotCommand.safeTmpDir(cache, cache))

        assertEquals(listOf("proot-tmp-tab2"), ProotCommand.allTabTmpDirs(cache).map { it.name })

        assertEquals(0, LinuxRecovery.cleanTmp(link, cache))
        assertTrue("el destino del enlace no se toca", File(outside, "secreto").isFile)
        assertEquals("keep", File(outside, "secreto").readText())
        assertEquals(0, LinuxRecovery.cleanTmp(outside, cache))
        assertTrue(File(outside, "secreto").isFile)
        assertEquals(1, LinuxRecovery.cleanTmp(real, cache))
        assertTrue(real.listFiles().isNullOrEmpty() || real.listFiles()!!.isEmpty())
 // sin base: un enlace a la carpeta tampoco se vacía
        assertEquals(0, LinuxRecovery.cleanTmp(link))
        assertTrue(File(outside, "secreto").isFile)
    }
}
