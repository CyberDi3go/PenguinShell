/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.core.AppMatcher.App
import io.github.cyberdi3go.penguinshell.core.AppMatcher.Match
import org.junit.Assert.assertEquals
import org.junit.Test

class AppMatcherFoldTest {
    private val camara = App("Cámara", "com.sec.android.app.camera")
    private val mcd = App("McDonald's", "com.mcdonalds.app")
    private val ws = App("Wi-Fi Scanner", "x.wifi")
    private val apps = listOf(camara, mcd, ws, App("Calculadora", "x.calc"), App("Camera Pro", "x.campro"))

    @Test fun ignoraTildesMayusculasYSignos() {
        assertEquals(Match.One(camara), AppMatcher.resolve("camara", apps))
        assertEquals(Match.One(camara), AppMatcher.resolve("CÁMARA", apps))
        assertEquals(Match.One(mcd), AppMatcher.resolve("mcdonalds", apps))
        assertEquals(Match.One(mcd), AppMatcher.resolve("Mc Donalds", apps))
        assertEquals(Match.One(ws), AppMatcher.resolve("wifiscanner", apps))
        assertEquals(Match.One(ws), AppMatcher.resolve("wifi", apps))
    }

    @Test fun exactoGana() {
        val a = App("Notas", "x.n"); val b = App("Notas Pro", "x.np")
        assertEquals(Match.One(a), AppMatcher.resolve("notas", listOf(a, b)))
        assertEquals(0, AppMatcher.score("mc-donald's", mcd))
    }

    @Test fun casosVacios() {
        val emoji = App("★★", "x.star")
        val all = apps + emoji
        assertEquals(null, AppMatcher.score("'-", mcd))
        assertEquals(Match.None, AppMatcher.resolve("'-", all))
        assertEquals(Match.None, AppMatcher.resolve("  ", all))
        assertEquals(emptyList<App>(), AppMatcher.rank("'-", all))
        assertEquals(null, AppMatcher.score("camara", emoji))
    }
}

class SuggesterFoldTest {
    @Test fun predictSinTildes() {
        val apps = listOf(AppMatcher.App("Cámara", "x.cam"), AppMatcher.App("YouTube", "x.yt"))
 // sin predicción en gris de nombres de apps.
        assertEquals(null, Suggester.predict("cam", emptyList(), emptyList(), apps))
        assertEquals(null, Suggester.predict("you", emptyList(), emptyList(), apps))
    }
}
