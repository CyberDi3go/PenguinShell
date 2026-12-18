/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.core.AppMatcher.App
import io.github.cyberdi3go.penguinshell.ui.linux.AnsiStripper
import io.github.cyberdi3go.penguinshell.ui.linux.LineChunk
import io.github.cyberdi3go.penguinshell.ui.linux.OutputBurst
import io.github.cyberdi3go.penguinshell.ui.linux.SessionLineAssembler
import io.github.cyberdi3go.penguinshell.ui.terminal.EditLine
import io.github.cyberdi3go.penguinshell.ui.terminal.ExtraKeys
import io.github.cyberdi3go.penguinshell.ui.terminal.KeyAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** `clear`, apps sin distinguir mayúsculas y Ctrl+D. */
class R24Test {

 // ------------------------------------------------------------ clear

 /** Causa real: el `clear` de bash llega en un trozo y el prompt en otro de la misma ráfaga. */
    @Test fun clearSeConservaAlFusionarLaRafaga() {
        val a = LineChunk(emptyList(), "", cleared = true)
        val b = LineChunk(emptyList(), "user@equipo:~$ ", cleared = false)
        val m = OutputBurst.merge(a, b, 5000)
        assertTrue(m.cleared)
        assertEquals("user@equipo:~$ ", m.current)
    }

    @Test fun clearDespuesDeSalidaDescartaLoAnterior() {
        val a = LineChunk(listOf("vieja"), "", cleared = false)
        val b = LineChunk(listOf("nueva"), "$ ", cleared = true)
        val m = OutputBurst.merge(a, b, 5000)
        assertTrue(m.cleared)
        assertEquals(listOf("nueva"), m.completed)
    }

    @Test fun sinClearNoSeInventaUno() {
        val m = OutputBurst.merge(LineChunk(listOf("a"), ""), LineChunk(listOf("b"), "$ "), 5000)
        assertFalse(m.cleared)
        assertEquals(listOf("a", "b"), m.completed)
    }

 /** Del pty a la ráfaga: eco, `ESC[H ESC[2J ESC[3J` y prompt en tres lecturas. */
    @Test fun clearDeLinuxDeExtremoAExtremo() {
        val strip = AnsiStripper(markers = true)
        val asm = SessionLineAssembler()
        var burst: LineChunk? = null
        for (raw in listOf("clear\r\n", "\u001b[H\u001b[2J\u001b[3J", "user@equipo:~$ ")) {
            burst = OutputBurst.merge(burst, asm.feed(strip.feed(raw)), 5000)
        }
        assertTrue(burst!!.cleared)
        assertTrue(burst.completed.isEmpty())
        assertEquals("user@equipo:~$ ", burst.current)
    }

    private fun ctx(guest: Set<String> = emptySet(), apps: List<App> = emptyList(), launcher: Set<String> = setOf("clear", "open", "settings")) =
        LineRouter.Context(
            isLauncherCommand = { it.lowercase() in launcher },
            hasGuestCommand = { it in guest },
            isApp = { n -> AppMatcher.resolve(n, apps) is AppMatcher.Match.One },
            linux = LineRouter.Linux.INSTALLED,
            isExactApp = { n -> (AppMatcher.resolve(n, apps) as? AppMatcher.Match.One)?.app?.let { AppMatcher.isExactLabel(n, it.label) } == true },
        )

    @Test fun clearASecasLoHaceElLauncherSinDespertarLinux() {
        val r = LineRouter.decide("clear", ctx(guest = setOf("clear")))
        assertEquals(LineRouter.Target.LAUNCHER, r.target)
        assertEquals("clear", r.command)
    }

    @Test fun clearConLinuxEnMarchaVaALaDistro() {
        val c = LineRouter.Context({ it == "clear" }, { it == "clear" }, linuxRunning = true)
        assertEquals(LineRouter.Target.LINUX, LineRouter.decide("clear", c).target)
    }

    @Test fun clearConArgumentosOExplicitoVaALinux() {
        assertEquals(LineRouter.Target.LINUX, LineRouter.decide("clear -x", ctx(guest = setOf("clear"))).target)
        assertEquals(LineRouter.Target.LINUX, LineRouter.decide("!clear", ctx(guest = setOf("clear"))).target)
    }

 // ------------------------------------------------------------ apps sin distinguir mayúsculas

    private val firefox = App("Firefox", "org.mozilla.firefox")
    private val vlc = App("VLC", "org.videolan.vlc")
    private val tg = App("Telegram", "org.telegram.messenger")
    private val mc = App("McDonald's", "com.mcdonalds.app")
    private val apps = listOf(firefox, vlc, tg, mc)
    private val guest = setOf("firefox", "vlc", "ls", "git")

    @Test fun appQueChocaConElPathAbreLaAppEnCualquierCaja() {
        for (t in listOf("firefox", "Firefox", "FIREFOX", "fIrEfOx", "vlc", "VLC", "Vlc")) {
            val r = LineRouter.decide(t, ctx(guest, apps))
            assertEquals(t, LineRouter.Target.APP, r.target)
        }
    }

    @Test fun ordenesDeLinuxSiguenSiendoDeLinux() {
        assertEquals(LineRouter.Target.LINUX, LineRouter.decide("ls", ctx(guest, apps)).target)
        assertEquals(LineRouter.Target.LINUX, LineRouter.decide("firefox --version", ctx(guest, apps)).target)
        assertEquals(LineRouter.Target.LINUX, LineRouter.decide("!firefox", ctx(guest, apps)).target)
        assertEquals(LineRouter.Target.LINUX, LineRouter.decide("linux firefox", ctx(guest, apps)).target)
    }

    @Test fun appSinChoqueEnMinusculasMayusculasYMixto() {
        for (t in listOf("telegram", "TELEGRAM", "Telegram", "tElEgRaM", "mcdonalds", "MCDONALD'S", "Mcdonald's")) {
            assertEquals(t, LineRouter.Target.APP, LineRouter.decide(t, ctx(guest, apps)).target)
            assertTrue(t, AppMatcher.resolve(t, apps) is AppMatcher.Match.One)
        }
    }

    @Test fun ordenDelLauncherNoDistingueMayusculasYGana() {
        val withSettings = apps + App("Settings", "com.android.settings")
        assertEquals(LineRouter.Target.LAUNCHER, LineRouter.decide("settings", ctx(guest, withSettings)).target)
        assertEquals(LineRouter.Target.LAUNCHER, LineRouter.decide("Settings", ctx(guest, withSettings)).target)
    }

    @Test fun nombreExactoSinMayusculasNiTildes() {
        assertTrue(AppMatcher.isExactLabel("firefox", "Firefox"))
        assertTrue(AppMatcher.isExactLabel("CAMARA", "Cámara"))
        assertTrue(AppMatcher.isExactLabel("google maps", "Google Maps"))
        assertTrue(AppMatcher.isExactLabel("googlemaps", "Google Maps"))
        assertFalse(AppMatcher.isExactLabel("fire", "Firefox"))
        assertFalse(AppMatcher.isExactLabel("", "Firefox"))
    }

    @Test fun empatesSeListanIgualEnCualquierCaja() {
        val two = listOf(App("Notas", "a.notas"), App("Notas Pro", "b.notas"))
        for (t in listOf("not", "NOT", "Not")) {
            val m = AppMatcher.resolve(t, two)
            assertTrue(t, m is AppMatcher.Match.Many)
        }
        for (t in listOf("notas", "NOTAS", "Notas")) {
            assertEquals(t, "a.notas", (AppMatcher.resolve(t, two) as AppMatcher.Match.One).app.packageName)
        }
    }

    private fun ghost(t: String) = AppGhost.predict(
        t, apps, emptyMap(),
        isCommand = { w -> w in guest || w.lowercase() in guest },
        isGuestOnly = { w -> w in guest || w.lowercase() in guest },
    )

    @Test fun prediccionEnGrisEnCualquierCaja() {
        for (t in listOf("tel", "TEL", "Tel", "tElE")) {
            val g = ghost(t)!!
            assertEquals(t, tg, g.app)
            assertEquals(t, "Telegram".substring(t.length), g.suffix)
        }
    }

    @Test fun prediccionDeAppQueChocaConElPath() {
        for (t in listOf("firefox", "Firefox", "FIREFOX")) {
            val g = ghost(t)!!
            assertEquals(t, firefox, g.app)
            assertEquals("", g.suffix)
        }
        assertNull(ghost("ls"))
        assertNull(ghost("firefox --help"))
    }

    @Test fun ordenFuerteNoSePredice() {
        val g = AppGhost.predict("git", listOf(App("Git", "x.git")), emptyMap(), isCommand = { true }, isGuestOnly = { false })
        assertNull(g)
    }

 // ------------------------------------------------------------ Ctrl+D

    @Test fun ctrlDBorraBajoElCursor() {
        val a = ExtraKeys.ctrlCombo('d', EditLine("abc", 1))
        assertEquals(KeyAction.Edit(EditLine("ac", 1)), a)
        assertEquals(KeyAction.None, ExtraKeys.ctrlCombo('d', EditLine("abc", 3)))
        assertEquals(KeyAction.None, ExtraKeys.ctrlCombo('D', EditLine("", 0)))
    }
}
