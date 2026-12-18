/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.settings

import io.github.cyberdi3go.penguinshell.ui.linux.LinuxHelpTexts
import io.github.cyberdi3go.penguinshell.ui.linux.LinuxNotices
import io.github.cyberdi3go.penguinshell.ui.linux.PackageOfferGate
import io.github.cyberdi3go.penguinshell.ui.linux.PackageOfferSource
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ajustes de hostname e inactividad, avisos y ofrecimiento de paquetes. */
class R6SettingsRulesTest {

    @Test fun hostnamesValidos() {
        listOf("android", "a", "my-phone", "dev", "A1", "x".repeat(63)).forEach { assertTrue(it, HostnameRule.isValid(it)) }
        assertEquals("a1", HostnameRule.normalize(" A1 "))
    }

    @Test fun hostnamesInvalidos() {
        listOf("", "-a", "a-", "a_b", "a.b", "a b", "x".repeat(64), "ñ", "a\nb", "a\u001B[0m").forEach {
            assertFalse(it, HostnameRule.isValid(it))
            assertNotNull(it, HostnameRule.message(it))
        }
        assertNull(HostnameRule.message("android"))
        assertEquals("android", HostnameRule.DEFAULT)
    }

    @Test fun inactividadDe1a30PorDefecto5() {
        assertEquals(5, IdleMinutesRule.DEFAULT)
        assertEquals(1, IdleMinutesRule.parse("1"))
        assertEquals(30, IdleMinutesRule.parse(" 30 "))
        listOf("0", "31", "60", "-1", "5.5", "", "x").forEach { assertNull(it, IdleMinutesRule.parse(it)) }
        assertNotNull(IdleMinutesRule.message("31"))
        assertEquals(10, IdleMinutesRule.next(5))
        assertEquals(1, IdleMinutesRule.next(30))
        assertTrue(IdleMinutesRule.STEPS.all { IdleMinutesRule.isValid(it) })
    }

    @Test fun avisosCortosEnIngles() {
        assertEquals("Starting Linux…", LinuxNotices.STARTING)
        assertEquals("Linux stopped (idle)", LinuxNotices.STOPPED_IDLE)
        assertFalse(LinuxNotices.shouldShowStarting(800))
        assertTrue(LinuxNotices.shouldShowStarting(1200))
    }

    @Test fun ayudaDeRootYPaquetes() {
        val all = (LinuxHelpTexts.ROOT + LinuxHelpTexts.TAB + LinuxHelpTexts.SETTINGS).joinToString("\n") + LinuxHelpTexts.OFFER_BODY
        assertTrue(all.contains("not of the phone"))
        assertTrue(all.contains("sudo -i"))
        assertTrue(all.contains("'su'"))
        assertTrue(all.contains("bash-completion") && all.contains("procps") && all.contains("libterm-readline-gnu-perl"))
        assertFalse(all.lowercase().contains("die" + "go"))
        assertEquals("sudo apt-get install bash-completion procps libterm-readline-gnu-perl", LinuxHelpTexts.OFFER_COMMAND)
    }

    @Test fun ofrecimientoUnaSolaRespuesta() {
        var yes = 0
        var no = 0
        val src = object : PackageOfferSource {
            override val pending = MutableStateFlow(true)
            override fun accept() { yes++ }
            override fun decline() { no++ }
        }
        val g = PackageOfferGate(src)
        g.decline(); g.accept(); g.decline()
        assertEquals(0, yes)
        assertEquals(1, no)
    }
}
