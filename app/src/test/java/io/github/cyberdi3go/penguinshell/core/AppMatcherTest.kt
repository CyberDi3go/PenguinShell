/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.core.AppMatcher.App
import io.github.cyberdi3go.penguinshell.core.AppMatcher.Match
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppMatcherTest {
    private val chrome = App("Chrome", "com.android.chrome")
    private val maps = App("Google Maps", "com.google.android.apps.maps")
    private val gmail = App("Gmail", "com.google.android.gm")
    private val ha = App("Home Assistant", "io.homeassistant.companion.android")
    private val tg = App("Telegram", "org.telegram.messenger")
    private val tw = App("Twitch", "tv.twitch.android.app")
    private val camara = App("Cámara", "com.sec.android.app.camera")
    private val all = listOf(chrome, maps, gmail, ha, tg, tw, camara)

    @Test fun unasLetrasUnicasAbren() {
        assertEquals(Match.One(chrome), AppMatcher.resolve("chr", all))
        assertEquals(Match.One(tg), AppMatcher.resolve("tele", all))
    }

    @Test fun variasCandidatasNoAbrenNinguna() {
        val m = AppMatcher.resolve("t", all)
        assertTrue(m is Match.Many)
        assertEquals(listOf(tg, tw), (m as Match.Many).apps.take(2))
    }

    @Test fun nombreExactoGanaAunqueHayaMas() {
        val apps = all + App("Chrome Beta", "com.chrome.beta")
        assertEquals(Match.One(chrome), AppMatcher.resolve("chrome", apps))
    }

    @Test fun dosNombresExactosIgualesNoAbren() {
        val apps = listOf(chrome, App("Chrome", "com.otro.chrome"))
        assertTrue(AppMatcher.resolve("chrome", apps) is Match.Many)
    }

    @Test fun inicioDePalabraEIniciales() {
        assertEquals(Match.One(maps), AppMatcher.resolve("maps", all))
        assertEquals(Match.One(maps), AppMatcher.resolve("gm", listOf(maps, chrome)))
    }

    @Test fun sinTildesNiMayusculas() {
        assertEquals(Match.One(camara), AppMatcher.resolve("CAMARA", all))
    }

    @Test fun nadaCoincide() {
        assertEquals(Match.None, AppMatcher.resolve("zzz", all))
        assertEquals(Match.None, AppMatcher.resolve("   ", all))
    }

    @Test fun listaVaciaNoFalla() {
        assertEquals(Match.None, AppMatcher.resolve("chrome", emptyList()))
    }

    @Test fun difusaSoloSugiereNuncaAbre() {
        val wa = App("WhatsApp", "com.whatsapp")
        assertEquals(Match.None, AppMatcher.resolve("wtsp", listOf(wa, chrome)))
        assertEquals(listOf(wa), AppMatcher.rank("wtsp", listOf(wa, chrome)))
        assertTrue(AppMatcher.rank("wh", listOf(wa)).isNotEmpty()) // empieza por
        assertEquals(emptyList<App>(), AppMatcher.rank("xq", listOf(wa)))
    }

    @Test fun muchasAppsRapido() {
        val many = (1..2000).map { App("App number $it", "pkg.n$it") }
        val t0 = System.nanoTime()
        repeat(20) { AppMatcher.rank("num 5", many); AppMatcher.resolve("app number 1999", many) }
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("too slow: $ms ms", ms < 5000)
    }
}
