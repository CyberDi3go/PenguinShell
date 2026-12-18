/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.core.AppMatcher.App
import io.github.cyberdi3go.penguinshell.core.AppMatcher.Match
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppMatcherR8Test {
    private val cfg = App("Configuración", "com.android.settings")
    private val maps = App("Google Maps", "com.google.android.apps.maps")
    private val drive = App("Google Drive", "com.google.android.apps.docs")
    private val wa = App("WhatsApp", "com.whatsapp")
    private val wab = App("WhatsApp Business", "com.whatsapp.w4b")
    private val cam1 = App("Camera", "a.cam")
    private val cam2 = App("Camcorder", "b.cam")
    private val apps = listOf(cfg, maps, drive, wa, wab, cam1, cam2)

    @Test fun tildes() {
        assertEquals(Match.One(cfg), AppMatcher.resolve("configuracion", apps))
        assertEquals(Match.One(cfg), AppMatcher.resolve("CONFIGURACIÓN", apps))
    }

    @Test fun espacios() {
        assertEquals(Match.One(maps), AppMatcher.resolve("googlemaps", apps))
        assertEquals(Match.One(maps), AppMatcher.resolve("google maps", apps))
        assertEquals(Match.One(maps), AppMatcher.resolve("Google-Maps", apps))
        assertEquals(Match.One(maps), AppMatcher.resolve("google_m", apps))
    }

    @Test fun empateNoAdivina() {
        val m = AppMatcher.resolve("google", apps) as Match.Many
        assertEquals(setOf(maps, drive), m.apps.toSet())
        assertTrue(AppMatcher.resolve("cam", apps) is Match.Many)
    }

    @Test fun ganadorClaro() {
        assertEquals(Match.One(wa), AppMatcher.resolve("whats", apps))
        assertEquals(Match.One(wab), AppMatcher.resolve("whatsapp bus", apps))
    }

    @Test fun erratasSoloSeSugieren() {
        assertEquals(Match.None, AppMatcher.resolve("whatsap x", apps))
        assertEquals(Match.None, AppMatcher.resolve("goggle maps", apps))
        assertTrue(maps in AppMatcher.weak("goggle maps", apps))
        assertEquals(Match.None, AppMatcher.resolve("zzzz", apps))
        assertTrue(AppMatcher.weak("zzzz", apps).isEmpty())
    }

    @Test fun editDistance() {
        assertEquals(1, AppMatcher.editDistance("camra", "camera", 2))
        assertTrue(AppMatcher.editDistance("abc", "xyzxyz", 1) > 1)
    }

    @Test fun inyeccionNoEsNombre() {
        for (s in listOf("google; rm -rf /", "a && b", "x | y", "\$(reboot)", "`id`", "a\nb", "a > b", "\"x\"", "a\\b")) {
            assertFalse(s, AppMatcher.isPlainName(s))
        }
        assertTrue(AppMatcher.isPlainName("Google Maps"))
        assertTrue(AppMatcher.isPlainName("McDonald's"))
    }

    @Test fun quoteArgNoDejaEscapar() {
        assertEquals("Google Maps", AppMatcher.quoteArg("Google Maps"))
        val q = AppMatcher.quoteArg("McDonald's")
        assertEquals(listOf("McDonald's"), Tokenizer.parse("x $q").tokens.drop(1))
        val h = AppMatcher.quoteArg("a;b \$HOME \"c\" \\d")
        assertEquals(listOf("a;b \$HOME \"c\" \\d"), Tokenizer.parse(h).tokens)
        assertTrue(Chain.split("open $h") is Chain.Result.Single)
    }

    @Test fun routerAbreApp() {
        val ctx = LineRouter.Context({ it == "home" || it == "open" }, { false },
            { n -> (AppMatcher.resolve(n, listOf(App("Home Assistant", "x.ha"), maps)) as? Match.One) != null })
 // como en producción (TerminalViewModel), isExactApp comprueba el nombre exacto.
        val ctxExact = LineRouter.Context({ it == "home" || it == "open" }, { false },
            { n -> (AppMatcher.resolve(n, listOf(App("Home Assistant", "x.ha"), maps)) as? Match.One) != null },
            isExactApp = { n -> (AppMatcher.resolve(n, listOf(App("Home Assistant", "x.ha"), maps)) as? Match.One)?.app?.let { AppMatcher.isExactLabel(n, it.label) } == true })
        assertEquals(LineRouter.Route(LineRouter.Target.APP, "open home assistant"), LineRouter.decide("home assistant", ctxExact))
        assertEquals(LineRouter.Route(LineRouter.Target.APP, "open \"McDonald's\""),
            LineRouter.decide("McDonald's", LineRouter.Context({ false }, { false }, { true })))
    }

    @Test fun sugerenciasListanApps() {
        val s = Suggester.suggest("google m", listOf("set", "open"), emptyList(), apps)
        assertEquals("open Google Maps", s.first())
        val t = Suggester.suggest("config", listOf("config", "set"), emptyList(), apps)
        assertTrue("open Configuración" in t)
        assertTrue(Suggester.suggest("google; rm", listOf("set"), emptyList(), apps).isEmpty())
    }
}
