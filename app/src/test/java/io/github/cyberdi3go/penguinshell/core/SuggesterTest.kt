/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.core.AppMatcher.App
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggesterTest {
    private val cmds = listOf("home", "help", "hostname", "exit", "theme", "android")
    private val aliases = setOf("launcher")
    private val apps = listOf(
        App("Home Assistant", "io.homeassistant.companion.android"),
        App("Exit Games", "com.exit.games"),
        App("Android Auto", "com.google.android.projection.gearhead"),
        App("Chrome", "com.android.chrome"),
    )

    private fun s(p: String) = Suggester.suggest(p, cmds, aliases, apps, limit = 20)

    @Test fun emergenciaSiempreAntesQueApps() {
        for ((typed, exitName) in listOf("ho" to "home", "ex" to "exit", "andr" to "android")) {
            val r = s(typed)
            assertEquals("con «$typed»", exitName, r.first())
            val firstApp = r.indexOfFirst { it.startsWith("open ") }
            assertTrue("con «$typed» hay app sugerida", firstApp > 0)
        }
    }

    @Test fun appsVanComoOpen() {
        assertEquals(listOf("open Chrome"), s("chr"))
 // «Home Assistant» nunca se sugiere suelto: escrito tal cual ejecutaría «home».
        assertTrue(s("home").none { it == "Home Assistant" })
        assertTrue(s("home").contains("open Home Assistant"))
    }

    @Test fun comandosAntesQueApps() {
        val r = s("h")
        assertEquals(listOf("home", "help", "hostname"), r.take(3))
    }

    @Test fun vacioOLimiteCero() {
        assertTrue(s("").isEmpty())
        assertTrue(s("   ").isEmpty())
        assertTrue(Suggester.suggest("h", cmds, aliases, apps, limit = 0).isEmpty())
    }

    @Test fun respetaElLimite() {
        assertEquals(2, Suggester.suggest("h", cmds, aliases, apps, limit = 2).size)
    }

    @Test fun conEspacioUsaSubcomandos() {
 // green-crt
        assertEquals(listOf("theme green-crt"), s("theme gre"))
        assertEquals(emptyList<String>(), s("theme ve"))
    }

    private fun p(x: String) = Suggester.predict(x, cmds, aliases, apps)

    @Test fun prediccionEnGris() {
        assertEquals("exit", p("ex"))
        assertEquals("theme", p("the"))
        assertEquals("THeme", p("THe")) // respeta lo escrito
        assertEquals(null, p(""))
        assertEquals(null, p("theme")) // ya completo
        assertEquals(null, p("zzz"))
        assertEquals(null, p("chr")) // las apps no se predicen
        assertEquals(null, p("CHr"))
    }

    @Test fun prediccionNuncaCambiaUnaSalida() {
        assertEquals("home", p("ho")) // no «home assistant»
        assertEquals("exit", p("ex")) // no «exit games»
        assertEquals("android", p("andr")) // no «android auto»
        assertEquals(null, p("home"))
        assertEquals(null, p("exit"))
        assertEquals(null, p("android"))
    }

    @Test fun r4SinAppsEnPromptNiChips() {
 // predict (gris) ignora las apps; las sugerencias sin apps no listan ninguna.
        for (x in listOf("chr", "cam", "you", "ma")) assertEquals(null, p(x))
        val chips = Suggester.suggest("chr", cmds, aliases, emptyList(), 8, appOrder = false)
        assertTrue(chips.none { it.startsWith("open ") || it.contains("chrome", ignoreCase = true) })
        val src = java.io.File("src/main/java/io/github/cyberdi3go/penguinshell/core/CommandEngine.kt").readText()
        val body = src.substringAfter("fun suggest(partialLine").substringBefore("fun ")
 // User pidió que la barra predictiva liste las apps() instaladas; ahora sí pasa apps.
        assertTrue("CommandEngine.suggest debe pasar apps()", "apps()" in body)
    }
}
