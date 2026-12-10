/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.DeviceLockResult
import io.github.cyberdi3go.penguinshell.api.NoLinuxProvider
import io.github.cyberdi3go.penguinshell.api.PasswdFlow
import io.github.cyberdi3go.penguinshell.core.LineRouter.Target
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** regla única de contraseña, reparto de `linux passwd`, TAB y contrato por defecto. */
class R7PasswdCoreTest {
    private fun ok(s: String) = assertNull("«${s.replace("\n", "\\n")}»", PasswordRules.reject(s.toCharArray()))
    private fun bad(s: String) = assertNotNull("«${s.replace("\n", "\\n")}»", PasswordRules.reject(s.toCharArray()))

    @Test fun aceptaTalCualSinRecortarNiNormalizar() {
        ok("a")
        ok("  con espacios al principio y al final  ")
        ok("Mayúscula-Inicial")
        ok("ñandú é ü")
        ok("emoji 😀 fin")
        ok("a:b:c")
        ok("e\u0301") // e + acento combinado: no se normaliza, pero vale
        ok(" ")       // solo espacios: es una contraseña (se hashea tal cual)
        ok("x".repeat(PasswordRules.MAX_CHARS))
 // Los bytes son los del texto, sin trim ni NFC.
        assertArrayEquals(" Añ😀 ".toByteArray(Charsets.UTF_8), PasswordRules.utf8(" Añ😀 ".toCharArray()))
        assertArrayEquals("e\u0301".toByteArray(Charsets.UTF_8), PasswordRules.utf8("e\u0301".toCharArray()))
    }

    @Test fun rechazaVaciaLargaYControl() {
        assertEquals(PasswordRules.Problem.EMPTY, PasswordRules.problem(CharArray(0)))
        assertEquals(PasswordRules.Problem.TOO_LONG, PasswordRules.problem("x".repeat(PasswordRules.MAX_CHARS + 1).toCharArray()))
        for (s in listOf("a\nb", "a\rb", "abc\n", "\nabc", "a\r\nb", "a\tb", "a\u0000b", "a\u001bb", "a\u0007", "a\u007fb",
            "a\u0080b", "a\u0085b", "a\u009fb", "ok\u0001")) bad(s)
 // C0 completo, DEL y C1 completo.
        for (c in (0..0x1f) + 0x7f + (0x80..0x9f)) assertEquals("U+%04X".format(c), PasswordRules.Problem.CONTROL, PasswordRules.problem(charArrayOf('a', c.toChar(), 'b')))
 // Justo fuera de esos rangos vale.
        ok("a\u0020b"); ok("a\u00a0b"); ok("a\u00ffb")
    }

    @Test fun rechazaSustitutosSueltosQueElCodificadorCambiariaPorInterrogante() {
        bad("a\ud83d")
        bad("\ude00a")
        bad("a\ud83dx")
        bad("a\ude00\ud83d")
        ok("a\ud83d\ude00")
 // El motivo nunca lleva la contraseña.
        assertFalse(PasswordRules.reject("sec\nret".toCharArray())!!.contains("sec"))
    }

    @Test fun igualdadEnTiempoConstanteYUtf8() {
        assertTrue(PasswordRules.sameChars("abc".toCharArray(), "abc".toCharArray()))
        assertFalse(PasswordRules.sameChars("abc".toCharArray(), "abd".toCharArray()))
        assertFalse(PasswordRules.sameChars("abc".toCharArray(), "abc ".toCharArray()))
        assertFalse(PasswordRules.sameChars("abc".toCharArray(), "ABC".toCharArray()))
        assertFalse(PasswordRules.sameChars("abc".toCharArray(), charArrayOf('a', 'b', 'c', '\u0000')))
        assertTrue(PasswordRules.sameChars(CharArray(0), CharArray(0)))
        try { PasswordRules.utf8("a\nb".toCharArray()); org.junit.Assert.fail() } catch (_: IllegalArgumentException) { }
    }

 // ------------------------------------------------------------ reparto, TAB, ayuda

    private val launcher = setOf("help", "clear", "which", "open", "set", "linux")
    private val guest = setOf("ls", "passwd", "sudo")
    private fun d(l: String) = LineRouter.decide(l, LineRouter.Context({ it in launcher }, { it in guest }, { false }, LineRouter.Linux.INSTALLED, false))

    @Test fun linuxPasswdEsDelLauncherYPasswdNormalSigueEnBash() {
        assertEquals(Target.LAUNCHER, d("linux passwd").target)
        assertEquals(Target.LAUNCHER, d("LINUX Passwd").target)
        assertTrue("passwd" in LineRouter.LINUX_SUBCOMMANDS)
        assertEquals(Target.LINUX, d("passwd").target)
        assertEquals(Target.LINUX, d("sudo passwd").target)
        assertEquals(Target.LINUX, d("!passwd").target)
    }

    @Test fun completadorYDocsConocenPasswd() {
        val names = listOf("linux", "help")
        assertEquals(CompleteResult.Replace("linux passwd "), CommandCompleter.complete("linux pa", names))
        assertTrue(CommandCompleter.subcommands("linux", names).contains("passwd"))
        assertTrue(CommandDocs.EXAMPLES["linux"].orEmpty().any { it.first == "linux passwd" })
    }

    @Test fun contratoPorDefectoSinLinux() {
        assertEquals(PasswdFlow.Idle, NoLinuxProvider.passwdFlow.value)
        val a = "uno".toCharArray(); val b = "uno".toCharArray()
        assertNotNull(NoLinuxProvider.onNewPassword(a, b))
        assertTrue(a.all { it == '\u0000' } && b.all { it == '\u0000' }) // borra aunque no haya Linux
        NoLinuxProvider.onDeviceLockResult(DeviceLockResult.CONFIRMED)
        NoLinuxProvider.onDeviceLockResult(true)
        NoLinuxProvider.cancelPasswd()
        assertEquals(PasswdFlow.Idle, NoLinuxProvider.passwdFlow.value)
    }
}
