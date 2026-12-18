/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.core.AppMatcher.App
import org.junit.Assert.assertEquals
import org.junit.Test

/** apps sin distinguir mayúsculas, espacios, tildes ni barras de escape. */
class R26CoreTest {
    private val apps = listOf(App("PS App", "x.ps"), App("Cámara", "x.cam"), App("Reader", "x.reader"), App("Notes", "x.notes"), App("Nano", "x.nano"))
    private fun ctx(linux: LineRouter.Linux = LineRouter.Linux.INSTALLED, guest: Set<String> = setOf("ps", "top", "nano")) = LineRouter.Context(
        isLauncherCommand = { it == "notes" || it == "clear" || it == "open" },
        hasGuestCommand = { it in guest },
        isApp = { n -> AppMatcher.resolve(n, apps) is AppMatcher.Match.One },
        linux = linux,
        isExactApp = { n -> (AppMatcher.resolve(n, apps) as? AppMatcher.Match.One)?.app?.let { AppMatcher.isExactLabel(n, it.label) } == true },
    )
    private fun d(t: String, c: LineRouter.Context = ctx()) = LineRouter.decide(t, c)

    @Test fun lineaEnteraIgualAlNombreAbreLaApp() {
        for (t in listOf("psapp", "ps app", "PSApp", "PS\\ App", "PS App", "ps  APP", "camara", "CÁMARA")) {
            assertEquals(t, LineRouter.Target.APP, d(t).target)
        }
        assertEquals("open PS App", d("PS\\ App").command)
    }

    @Test fun loDemasSigueSiendoLinux() {
        assertEquals(LineRouter.Target.LINUX, d("ps").target)
        assertEquals(LineRouter.Target.LINUX, d("ps aux").target)
        assertEquals(LineRouter.Target.LINUX, d("ps -app").target)
        assertEquals(LineRouter.Target.LINUX, d("ps app > x").target)
        assertEquals(LineRouter.Target.LINUX, d("!ps app").target)
        assertEquals(LineRouter.Target.LINUX, d("linux ps app").target)
        assertEquals(LineRouter.Target.LINUX, d("nano").target)
    }

 /** Hallazgo MEDIA: una app «Nano» no secuestra las órdenes de LINUX_COMMON escritas solas. */
    @Test fun appNanoNoSecuestraLaOrden() {
        for (t in listOf("nano", "Nano", "NANO", "vim", "sudo", "rm", "ssh")) {
            assertEquals(t, LineRouter.Target.LINUX, d(t).target)
        }
        assertEquals(LineRouter.Target.LAUNCHER, d("open nano").target)
        assertEquals(LineRouter.Target.APP, d("@nano").target)
        assertEquals(LineRouter.Target.APP, d("@Nano").target)
 // Hallazgo BAJO: `\.nano` no se compacta al nombre de la app.
        assertEquals(LineRouter.Target.UNKNOWN, d("\\.nano").target)
    }

    @Test fun formasDeForzarLaApp() {
        assertEquals(LineRouter.Target.LAUNCHER, d("open ps app").target)
        assertEquals(LineRouter.Target.APP, d("@ps app").target)
 // Una orden del launcher escrita sola sigue siendo del launcher aunque exista una app igual.
        assertEquals(LineRouter.Target.LAUNCHER, d("notes").target)
    }

    @Test fun builtinsConLinuxSinInstalar() {
        val none = ctx(LineRouter.Linux.NOT_INSTALLED, emptySet())
        assertEquals(LineRouter.Target.UNKNOWN, d("read", none).target)
        assertEquals(LineRouter.Target.LINUX, d("read").target)
    }
}
