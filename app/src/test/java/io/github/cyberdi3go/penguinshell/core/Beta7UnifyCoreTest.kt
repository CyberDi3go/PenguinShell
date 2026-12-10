/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import io.github.cyberdi3go.penguinshell.data.ConfigParser
import io.github.cyberdi3go.penguinshell.data.ConfigSchema
import io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/** command not found, hostname, `exit` y la contraseña en bytes. */
class R7UnifyCoreTest {

    private fun bash(): File? = listOf("/bin/bash", "/usr/bin/bash").map(::File).firstOrNull { it.canExecute() }

 // ------------------------------------------------------------ command not found

    @Test fun commandNotFoundComoBash() {
        val r = NotFound.result("grok")
        assertEquals(listOf("bash: grok: command not found"), r.lines.map { it.text })
        assertEquals(127, r.exitCode)
        assertEquals(OutputLine.Kind.STDERR, r.lines[0].kind)
        val s = NotFound.result("hepl", "help")
        assertEquals("Did you mean 'help'?", s.lines[1].text)
        assertEquals(OutputLine.Kind.INFO, s.lines[1].kind)
    }

 /** El texto es el mismo que da la bash real (la del rootfs Debian dice lo mismo: `bash: grok: command not found`). */
    @Test fun commandNotFoundIgualQueBashReal() {
        assumeTrue(bash() != null)
        val p = ProcessBuilder(bash()!!.path, "--norc", "--noprofile", "-i").redirectErrorStream(true)
        p.environment().apply { clear(); put("PATH", "/usr/bin:/bin"); put("TERM", "dumb"); put("PS1", "P> ") }
        val proc = p.start()
        proc.outputStream.use { it.write("grok_tl_no_existe\nexit\n".toByteArray()) }
        val out = proc.inputStream.readBytes().toString(Charsets.UTF_8)
        assertTrue(proc.waitFor(20, TimeUnit.SECONDS))
        assertTrue(out, out.lines().any { it.trim() == NotFound.line("grok_tl_no_existe") })
    }

    @Test fun nombreConEscapesSeSanea() {
        for (bad in listOf("\u001b[2J\u001b]0;pwn\u0007x", "a\rb\nc", "\u009b31mz", "e\u202ef", "x\u007fy")) {
            val l = NotFound.line(bad)
            assertTrue(l, l.none { it < ' ' || it == '\u007f' || it in '\u0080'..'\u009f' || it == '\u202e' })
            assertTrue(l.startsWith("bash: ") && l.endsWith(": command not found"))
        }
        assertEquals(NotFound.MAX_NAME, NotFound.sanitize("x".repeat(500)).length)
    }

 // ------------------------------------------------------------ hostname

    @Test fun hostnameSeNormalizaYPersisteHasta63() {
        assertEquals("dev", HostnameRule.normalize(" DEV "))
        assertNull(HostnameRule.normalize("Mi.Movil")) // no se sustituye '.' por '-'; se rechaza
        assertEquals("mi-movil-2", HostnameRule.normalize("Mi-Movil-2"))
        val long = "mobile-dev-pixel-con-un-nombre-bastante-largo-x" // 50 > 32 (la regla vieja lo perdía)
        assertEquals(long, SettingsStoreImpl.sanitize(TerminalSettings(host = long)).host)
        assertEquals("dev", SettingsStoreImpl.sanitize(TerminalSettings(host = "DEV")).host)
        assertEquals("android", SettingsStoreImpl.sanitize(TerminalSettings(host = "\$(id)")).host)
        val key = ConfigSchema.find("host")!!
        assertEquals(long, key.parse(long))
        for (bad in listOf("\$(touch /tmp/pwn)", "`id`", "\\[x", "a b", "-a", "x".repeat(64))) {
            assertNull(bad, HostnameRule.normalize(bad))
            assertNull(bad, key.parse(bad))
        }
    }

    @Test fun importarHostInvalidoSeRechazaYSeConservaElAnterior() {
        val prev = TerminalSettings(host = "dev")
        val fail = ConfigParser.parse("host = not valid!!\n")
        assertTrue(fail is ConfigParser.Result.Fail)
        val errors = (fail as ConfigParser.Result.Fail).errors.joinToString("\n")
        assertTrue(errors, errors.contains("host"))
 // Un solo error: no se aplica nada; el valor anterior sigue.
        assertEquals("dev", prev.host)
        val dots = ConfigParser.parse("host = foo.bar\n")
        assertTrue(dots is ConfigParser.Result.Fail)
        val tooLong = ConfigParser.parse("host = " + "x".repeat(64) + "\n")
        assertTrue(tooLong is ConfigParser.Result.Fail)
        val ok = ConfigParser.parse("host = DEV\n") as ConfigParser.Result.Ok
        assertEquals("dev", ok.parsed.settings["host"])
        assertEquals("dev", ok.parsed.applyTo(prev).host)
        val key = ConfigSchema.find("host")!!
        assertNull(key.parse("foo_bar"))
        assertNull(key.parse(""))
        assertEquals("dev", key.parse("DEV"))
    }

    @Test fun ps1NoDejaPasarNadaEjecutable() {
        for (bad in listOf("\$(touch /tmp/pwn)", "`touch /tmp/pwn`", "\\[\$(id)\\]", "a'b")) {
            val e = PromptFormat.escapePs1(bad)
            assertTrue(e, e.none { it in "\\$`'\"" })
        }
        assertEquals("\\u@dev:\\w $ ", PromptFormat.ps1("dev", false))
        assertEquals("\\u@dev:\\w# ", PromptFormat.ps1("dev", true))
        assertEquals("\\u@android:\\w $ ", PromptFormat.ps1("\$(id)", false))
    }

 // ------------------------------------------------------------ exit

    @Test fun exitConLaShellDeUsuarioLibreVaABash() {
        val ctx = { user: Boolean -> LineRouter.Context({ it == "exit" || it == "logout" || it == "home" }, { false }, userShell = user) }
        assertEquals(LineRouter.Target.LINUX, LineRouter.decide("exit", ctx(true)).target)
        assertEquals(LineRouter.Target.LINUX, LineRouter.decide("logout", ctx(true)).target)
        assertEquals(LineRouter.Target.LINUX, LineRouter.decide("exit 3", ctx(true)).target)
 // Parado: `exit` sigue siendo la salida de emergencia; `home` lo es siempre.
        assertEquals(LineRouter.Target.LAUNCHER, LineRouter.decide("exit", ctx(false)).target)
        assertEquals(LineRouter.Target.LAUNCHER, LineRouter.decide("home", ctx(true)).target)
    }

 // ------------------------------------------------------------ contraseña (preparado para BUILD)

 /**
 * Lo que sale de `SecretInput.utf8(chars, newline = true)` (lo que usa `sendSecret`) leído por
 * un «sudo falso» (`read -rs`) en bash real: exactamente lo escrito más un solo `\n`.
 */
    @Test fun sudoFalsoRecibeLaContrasenaExacta() {
        for (pw in listOf("hunter2", "pä ss wörd", "a\\b'c\"d\$e", "ñ€\uD83D\uDE00")) {
            val bytes = io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.utf8(pw.toCharArray(), newline = true)
            val expected = pw.toByteArray(Charsets.UTF_8) + byteArrayOf('\n'.code.toByte())
            assertArrayEquals(pw, expected, bytes)
            assertEquals(1, bytes.count { it == '\n'.code.toByte() })
            if (bash() == null) continue
            val p = ProcessBuilder(bash()!!.path, "--norc", "--noprofile", "-c", "IFS= read -rs pw; printf '%s' \"\$pw\" | od -An -tx1 -v").start()
            p.outputStream.use { it.write(bytes) }
            val hex = p.inputStream.readBytes().toString(Charsets.US_ASCII).split(Regex("\\s+")).filter { it.isNotEmpty() }
            assertTrue(p.waitFor(10, TimeUnit.SECONDS))
            assertEquals(pw, pw.toByteArray(Charsets.UTF_8).map { "%02x".format(it) }, hex)
            io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.wipe(bytes)
            assertTrue(bytes.all { it == 0.toByte() })
        }
    }

    @Test fun lineaConEspacioNoVaAlHistorialDeLaCola() {
 // Las órdenes encoladas pasan por HistoryRules igual que las demás.
        assertFalse(HistoryRules.storable(" secreto"))
        assertFalse(HistoryRules.echoAllowsRecording(false))
        assertFalse(HistoryRules.echoAllowsRecording(null))
    }
}
