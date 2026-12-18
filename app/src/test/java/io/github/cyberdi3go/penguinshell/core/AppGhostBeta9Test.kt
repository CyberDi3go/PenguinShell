/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.core.AppMatcher.App
import io.github.cyberdi3go.penguinshell.ui.components.HistorySwipeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppGhostR9Test {
    private val wa = App("WhatsApp", "com.whatsapp")
    private val wab = App("WhatsApp Business", "com.whatsapp.w4b")
    private val wear = App("Wear OS", "com.google.wear")
    private val insta = App("Instagram", "com.instagram.android")
    private val cfg = App("Configuración", "com.android.settings")
    private val maps = App("Google Maps", "com.google.android.apps.maps")
    private val apps = listOf(wa, wab, wear, insta, cfg, maps)
    private val noCmd: (String) -> Boolean = { false }
    private fun p(t: String, usage: Map<String, AppPrefs.Usage> = emptyMap(), cmd: (String) -> Boolean = noCmd) =
        AppGhost.predict(t, apps, usage, cmd)

    @Test fun insPredicesInstagram() {
        val g = p("ins")!!
        assertEquals(insta, g.app)
        assertEquals("tagram", g.suffix)
    }

    @Test fun wSinUsoLaMasCortaYConUsoLaMasUsada() {
        assertEquals(wear, p("w")!!.app)
        val u = mapOf("com.whatsapp" to AppPrefs.Usage(5, 100L), "com.google.wear" to AppPrefs.Usage(1, 200L))
        val g = p("w", u)!!
        assertEquals(wa, g.app)
        assertEquals("hatsApp", g.suffix)
    }

    @Test fun empateDeUsoGanaLaReciente() {
        val u = mapOf("com.whatsapp" to AppPrefs.Usage(3, 100L), "com.whatsapp.w4b" to AppPrefs.Usage(3, 900L))
        assertEquals(wab, p("whats", u)!!.app)
    }

    @Test fun exactaGanaAunqueOtraSeUseMas() {
        val u = mapOf("com.whatsapp.w4b" to AppPrefs.Usage(50, 900L))
        val g = p("whatsapp", u)!!
        assertEquals(wa, g.app)
        assertEquals("", g.suffix)
    }

    @Test fun tildesYMayusculas() {
        assertEquals("ión", p("configurac")!!.suffix)
        assertEquals(cfg, p("CONFIGURACION")!!.app)
        assertEquals("Maps", p("google ")!!.suffix)
    }

    @Test fun ordenRealGanaALaApp() {
        val real: (String) -> Boolean = { it == "ls" || it == "insmod" || it == "w" }
        assertNull(p("ls", cmd = real))
        assertNull(p("w", cmd = real))
        assertEquals(wa, p("wh", cmd = real)!!.app)
        assertNull(p("cd", cmd = noCmd))
        assertNull(AppGhost.predict("echo hi", listOf(App("echo hi app", "x.e")), emptyMap(), noCmd))
        assertTrue(AppGhost.firstWordIsCommand("LS -la") { it == "ls" })
    }

    @Test fun nadaRaroNiVacio() {
        assertNull(p(""))
        assertNull(p(" w"))
        assertNull(p("w; reboot"))
        assertNull(p("ins\$(id)"))
        assertNull(p("zzz"))
    }

    @Test fun claveConActividad() {
        assertEquals("com.a.b/com.a.b.Contacts", AppKey.of("com.a.b", null, "com.a.b.Contacts"))
        assertEquals(AppKey.Parts("com.a.b", 10L, "com.a.b.Main\$X"), AppKey.parse("com.a.b/com.a.b.Main\$X@10"))
        assertEquals(AppKey.Parts("com.a.b", null, null), AppKey.parse("com.a.b"))
        assertNull(AppKey.parse("com.a.b/../x"))
        assertNull(AppKey.parse("com.a.b; rm"))
    }

    @Test fun zonasDelGesto() {
        assertTrue(HistorySwipeZone.isHistoryHalf(800f, 1000f, true))
        assertTrue(HistorySwipeZone.isHistoryHalf(500f, 1000f, true))
        assertFalse(HistorySwipeZone.isHistoryHalf(499f, 1000f, true))
        assertFalse(HistorySwipeZone.isHistoryHalf(800f, 1000f, false))
        assertFalse(HistorySwipeZone.isHistoryHalf(800f, 0f, true))
        assertTrue(HistorySwipeZone.splitFor(1080, 2340))
        assertFalse(HistorySwipeZone.splitFor(2340, 1080))
    }
}
