package org.nivoshell.penguinshell.full.linux

import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.RealLinux

/** Los guiones que se escriben en Debian, ejecutados con bash de verdad. */
class RealProgramsTest {
    @get:Rule val tmp = TemporaryFolder()

    private class Ran(val code: Int, val out: String, val err: String)

    private fun bash(script: File, vararg args: String, env: Map<String, String> = emptyMap()): Ran {
        assumeTrue(File("/bin/bash").canExecute())
        val err = tmp.newFile()
        val p = ProcessBuilder(listOf("/bin/bash", script.path) + args).redirectError(err).also { it.environment().putAll(env) }.start()
        p.outputStream.close()
        val out = p.inputStream.bufferedReader().readText()
        assertTrue(p.waitFor(20, TimeUnit.SECONDS))
        return Ran(p.exitValue(), out, err.readText())
    }
    private fun script(name: String, text: String) = File(tmp.root, name).apply { writeText(text) }

    @Test fun losGuionesTienenSintaxisValida() {
        assumeTrue(File("/bin/bash").canExecute())
        for ((n, t) in listOf("need" to MissingPrograms.SCRIPT, "red" to RedScript.SCRIPT, "tl-android" to AndroidBridge.SCRIPT, "handler" to MissingPrograms.HANDLER)) {
            assertFalse(n, '¤' in t || '@' + "MAP@" in t || "@HELP@" in t)
            val p = ProcessBuilder("/bin/bash", "-n", script(n, t).path).redirectErrorStream(true).start()
            assertEquals(n, "", p.inputStream.bufferedReader().readText())
        }
    }

    @Test fun cadaProgramaTieneSuPaquete() {
        assertEquals("bind9-dnsutils", MissingPrograms.packagesFor("dig"))
        assertEquals("openssh-client", MissingPrograms.packagesFor("ssh"))
        assertEquals("btop", MissingPrograms.packagesFor("btop"))
        assertEquals(null, MissingPrograms.packagesFor("noexiste"))
        val names = MissingPrograms.PACKAGES.flatMap { it.first.split('|') } + MissingPrograms.SAME_NAME
        assertEquals("sin repetidos", names.size, names.toSet().size)
        // Todo lo que antes se imitaba se puede instalar o viene de serie.
        val builtin = setOf("echo", "whoami", "uname", "env", "export", "unset", "date", "df", "type", "which", "seq", "rev", "base64", "find", "net", "xdg-open")
        for (n in RealLinux.IMITATIONS - builtin) assertTrue(n, MissingPrograms.packagesFor(n) != null)
    }

    @Test fun sinPersonaDelanteNoInstalaNada() {
        val r = bash(script("need", MissingPrograms.SCRIPT.replace("found=\$(type -P", "found=\$(false && type -P")), "btop")
        assertEquals(127, r.code)
        assertEquals("btop: no está instalado. Instálalo con: sudo apt install btop\n", r.err)
        assertTrue(bash(script("need", MissingPrograms.SCRIPT), "systemctl-x-noexiste").err.contains("orden no encontrada"))
    }

    @Test fun laRedNoAceptaOpcionesDisfrazadasDeEquipo() {
        val red = script("red", RedScript.SCRIPT)
        for (a in listOf("-f", "a b", "x;ls", "\$(id)", "`id`")) {
            val r = bash(red, "ping", a)
            assertEquals(a, 2, r.code); assertTrue(r.err, r.err.contains("dirección no válida"))
        }
        assertEquals(2, bash(red, "loquesea", "x").code)
        assertTrue(bash(red).out.contains("red cert ejemplo.com"))
    }

    @Test fun lasOrdenesDeAndroidContestanDesdeDebian() {
        val root = tmp.newFolder("rootfs")
        val dir = AndroidBridge.prepare(root)
        val s = script("tl-android", AndroidBridge.SCRIPT.replace("d=/${AndroidBridge.DIR}", "d='${dir.path}'"))
        val seen = ArrayList<List<String>>()
        val server = Thread {
            while (!Thread.currentThread().isInterrupted) {
                dir.list().orEmpty().filter { it.endsWith(".req") }.forEach { n ->
                    AndroidBridge.serve(dir, n) { a -> seen += a; if (a[0] == "open") CommandResult.error("open: no existe") else CommandResult.ok("Maps  com.x", "Ñu") }
                }
                try { Thread.sleep(5) } catch (_: InterruptedException) { return@Thread }
            }
        }.apply { isDaemon = true; start() }
        try {
            val a = bash(s, "lsapps", "un filtro", "\$(id)")
            assertEquals("Maps  com.x\nÑu\n", a.out); assertEquals(0, a.code)
            assertEquals(listOf("lsapps", "un filtro", "\$(id)"), seen.single())
            val b = bash(s, "open", "nada")
            assertEquals(1, b.code); assertEquals("open: no existe\n", b.err)
            assertEquals("fuera de la lista", 126, bash(s, "clip").code)
            assertEquals(126, bash(s, "red", "ping", "x").code)
            assertEquals("no deja restos", emptyList<String>(), dir.list()!!.toList())
        } finally { server.interrupt() }
    }

    @Test fun elPuenteNoSigueEnlacesNiAceptaNombresRaros() {
        val dir = AndroidBridge.prepare(tmp.newFolder("r2"))
        val secret = File(tmp.root, "secreto").apply { writeText("open\u0000x") }
        java.nio.file.Files.createSymbolicLink(File(dir, "1-1.req").toPath(), secret.toPath())
        var ran = false
        AndroidBridge.serve(dir, "1-1.req") { ran = true; CommandResult.EMPTY }
        AndroidBridge.serve(dir, "../1-1.req") { ran = true; CommandResult.EMPTY }
        assertFalse(ran); assertTrue(secret.exists())
        assertEquals("solo texto: lo que abre pantallas no", 1,
            AndroidBridge.answer(listOf("open")) { CommandResult(action = CommandResult.Action.OPEN_SETTINGS) }.exitCode)
        for (n in listOf("clip", "notes", "notif", "call", "uninstall", "config", "screenshot")) assertFalse(n, n in RealLinux.BRIDGED)
    }
}
