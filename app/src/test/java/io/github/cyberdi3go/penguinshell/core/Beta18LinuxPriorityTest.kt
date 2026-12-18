/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.core.LineRouter.Target
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class R18LinuxPriorityTest {
    private val launcher = setOf(
        "help", "clear", "fastfetch", "which", "open", "set", "linux", "apps", "fastfetch-android", "clear-android",
    )
    private val guest = setOf("ls", "apt", "fastfetch", "clear")
    private fun ctx(linux: LineRouter.Linux = LineRouter.Linux.INSTALLED) = LineRouter.Context(
        { it in launcher }, { it in guest }, { false }, linux,
    )
    private fun d(l: String, c: LineRouter.Context = ctx()) = LineRouter.decide(l, c)

    @Test fun fastfetchVaALinuxConSesion() {
        val r = d("fastfetch")
        assertEquals(Target.LINUX, r.target)
        assertEquals("fastfetch", r.command)
    }

    @Test fun fastfetchAndroidVaAInterno() {
        val r = d("fastfetch-android")
        assertEquals(Target.LAUNCHER, r.target)
        assertEquals("fastfetch", r.command)
    }

    @Test fun sinLinuxVaAInterno() {
        assertEquals(Target.LAUNCHER, d("fastfetch", ctx(LineRouter.Linux.NOT_INSTALLED)).target)
        assertEquals(Target.LAUNCHER, d("fastfetch", ctx(LineRouter.Linux.UNAVAILABLE)).target)
        assertEquals(Target.LAUNCHER, d("clear", ctx(LineRouter.Linux.NOT_INSTALLED)).target)
    }

    @Test fun internoExclusivoSinCambios() {
        assertEquals(Target.LAUNCHER, d("help").target)
        assertEquals(Target.LAUNCHER, d("which ls").target)
        assertEquals(Target.LAUNCHER, d("open Maps").target)
        assertEquals(Target.LAUNCHER, d("set theme nord").target)
        assertEquals(Target.LAUNCHER, d("apps").target)
        assertEquals(Target.LAUNCHER, d("linux install").target)
    }

    @Test fun helpListaAliasAndroid() {
        val aliases = LineRouter.displayAliases("fastfetch", emptyList())
        assertTrue("fastfetch-android" in aliases)
        assertEquals("fastfetch-android", LineRouter.androidAlias("fastfetch"))
        assertFalse(LineRouter.androidAlias("help") != null)
        val reg = CommandsBootstrap.buildRegistry()
        assertEquals(reg.find("fastfetch"), reg.find("fastfetch-android"))
        val ghost = Suggester.predict("fastfetch", reg.names(), emptyList(), emptyList())
        assertFalse(ghost?.contains("-android") == true)
    }
}
