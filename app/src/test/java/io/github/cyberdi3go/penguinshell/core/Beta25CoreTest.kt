/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.core.AppMatcher.App
import io.github.cyberdi3go.penguinshell.ui.terminal.FollowBottom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/** hallazgos de la revisión y registro local de fallos. */
class R25CoreTest {
    private val apps = listOf(App("Foo Bar", "x.foobar"), App("Foo", "x.foo"), App("Reader", "x.reader"), App("Jobs Finder", "x.jobs"))
    private fun ctx(guest: Set<String> = setOf("foo")) = LineRouter.Context(
        isLauncherCommand = { false },
        hasGuestCommand = { it in guest },
        isApp = { n -> AppMatcher.resolve(n, apps) is AppMatcher.Match.One },
        linux = LineRouter.Linux.INSTALLED,
        isExactApp = { n -> (AppMatcher.resolve(n, apps) as? AppMatcher.Match.One)?.app?.let { AppMatcher.isExactLabel(n, it.label) } == true },
    )

 // b. nombre exacto solo sin argumentos
    @Test fun nombreExactoSoloSinArgumentos() {
        assertEquals(LineRouter.Target.APP, LineRouter.decide("foo", ctx()).target)
        assertEquals(LineRouter.Target.APP, LineRouter.decide("FOO", ctx()).target)
 // la línea entera igual al nombre de una app («Foo Bar») abre la app.
        assertEquals(LineRouter.Target.APP, LineRouter.decide("foo bar", ctx()).target)
        assertEquals(LineRouter.Target.LINUX, LineRouter.decide("foo -bar", ctx()).target)
    }

 // c. Intro descarta los mismos builtins de bash que la predicción en gris
    @Test fun builtinsDeBashNuncaAbrenAppNiSePredicen() {
        for (t in listOf("read", "jobs", "read later", "jobs finder")) {
            assertEquals(t, LineRouter.Target.LINUX, LineRouter.decide(t, ctx(emptySet())).target)
            assertNull(t, AppGhost.predict(t, apps, emptyMap(), isCommand = { false }))
        }
 // Lo que no es builtin sigue abriendo la app.
        assertEquals(LineRouter.Target.APP, LineRouter.decide("reader", ctx(emptySet())).target)
    }

 // a. volver a la app fuerza seguir el final; lo demás respeta la lectura
    @Test fun followSoloSeFuerzaAlVolverALaApp() {
        val f = FollowBottom()
        assertFalse(f.onResume(0)) // primer valor
        assertFalse(f.onResume(0)) // teclado / giro: mismo tick
        assertTrue(f.onResume(1)) // volver a la app
        assertFalse(f.onResume(1))
    }

 // registro local de fallos
    @Test fun crashLogGuardaPilaYContextoSinDatosYLoBorra() {
        val dir = Files.createTempDirectory("b25").toFile()
        CrashLog.install(dir, "1.0.0-beta")
        CrashLog.tuiState = { "alt=on grid=40x18 pendingExit=false lastCsi=?1049h" }
        CrashLog.tuiEvent("reenter 40x18")
        CrashLog.record("main", IndexOutOfBoundsException("index 40 out of bounds for length 40"))
        CrashLog.record("main", IllegalStateException("/data/user/0/x/files/secret.txt"))
        val last = CrashLog.last()!!
        assertTrue(last.startsWith("=== crash "))
        assertTrue(last.contains("java.lang.IllegalStateException: <message omitted>"))
        assertFalse(last.contains("secret"))
        val all = CrashLog.read()!!
        assertTrue(all.contains("index 40 out of bounds for length 40"))
        assertTrue(all.contains("tui: alt=on grid=40x18"))
        assertTrue(all.contains("reenter 40x18"))
        CrashLog.linuxExit(0) { "X" }
        CrashLog.linuxExit(1) { "X" }
        assertFalse(CrashLog.last()!!.contains("proot/bash"))
        CrashLog.linuxExit(139) { if (it == 11) "SIGSEGV" else "#$it" }
        assertTrue(CrashLog.last()!!.contains("signal SIGSEGV (exit 139)"))
        assertTrue(CrashLog.clear())
        assertNull(CrashLog.read())
        dir.deleteRecursively()
    }

    @Test fun crashLogNoPasaDelTope() {
        var all = ""
        repeat(200) { all = CrashLog.trimToLimit(all, "=== crash $it\n" + "x".repeat(900) + "\n") }
        assertTrue(all.toByteArray().size <= CrashLog.MAX_BYTES)
        assertTrue(all.startsWith("=== crash "))
        assertTrue(all.contains("=== crash 199"))
    }
}
