/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nivoshell.penguinshell.core.LineRouter.Target

/** Edición completa: lo que existe en Linux lo ejecuta Debian; el launcher abre apps y maneja el móvil. */
class RealLinuxTest {
    private val registry = CommandsBootstrap.buildRegistry(realLinux = true)
    private val apps = setOf("maps", "home assistant", "watch", "slack")
    private val aliases = mapOf("m" to "htop", "l" to "ls -lah", "casa" to "open Maps", "par" to "ping -c 2 \$1", "ls" to "ls --color")

    private fun ctx(linux: LineRouter.Linux = LineRouter.Linux.INSTALLED) = LineRouter.Context(
        isLauncherCommand = { registry.find(it) != null },
        hasGuestCommand = { it in setOf("ls", "bash", "python3", "less") },
        isApp = { n -> apps.any { it.startsWith(n.lowercase()) } },
        linux = linux,
        isExactApp = { it.lowercase() in apps },
        realLinux = true,
        launcherAlias = aliases::get,
        looksLikeLauncher = { RealLinux.looksLike(it, registry.names()) },
    )
    private fun to(line: String, linux: LineRouter.Linux = LineRouter.Linux.INSTALLED) = LineRouter.decide(line, ctx(linux)).target
    private fun command(line: String) = LineRouter.decide(line, ctx()).command

    @Test fun noQuedaNingunaImitacion() {
        for (n in RealLinux.IMITATIONS + listOf("neofetch", "ps", "banner", "fastfetch-android", "top-android")) assertNull(n, registry.find(n))
        for (n in listOf("open", "lsapps", "apps", "torch", "battery", "clear", "set", "man", "help", "calc", "srv", "red")) assertNotNull(n, registry.find(n))
        assertFalse("info" in registry.aliasesOf(registry.find("device")!!))
    }

    @Test fun losProgramasVanADebianAunqueNoEstenInstalados() {
        for (l in listOf("htop", "btop", "top", "ps aux", "fastfetch", "neofetch", "echo hola", "whoami", "uname -a", "df -h", "free -m", "date",
            "history", "history 20", "env", "export A=1", "cowsay hola", "sl", "cmatrix", "which ls", "type ls", "cal", "man ls", "hostname",
            "set -o vi", "nano x", "red dns ejemplo.com", "red ejemplo.com", "linux red ejemplo.com", "ll", "zzz", "!42")) assertEquals(l, Target.LINUX, to(l))
        assertEquals("sin Debian se explica cómo instalarlo", Target.NO_LINUX, to("htop", LineRouter.Linux.NOT_INSTALLED))
        assertEquals(Target.NO_LINUX, to("echo hola", LineRouter.Linux.NOT_INSTALLED))
    }

    @Test fun elLauncherConservaLoSuyo() {
        for (l in listOf("open maps", "lsapps", "lsapps cam", "apps", "torch on", "battery", "set theme nord", "set", "hostname movil", "history clear",
            "man open", "man", "man gestures", "alias", "alias x='open maps'", "alias t=htop", "unalias m", "red", "red ip", "srv", "linux red off",
            "linux install", "help", "clear", "open maps && torch on", "setings")) {
            val t = to(l)
            assertTrue("$l → $t", t == Target.LAUNCHER || (l == "setings" && t == Target.UNKNOWN))
        }
        assertEquals(Target.LINUX, to("unalias otro"))
        assertEquals(Target.LINUX, to("alias ls='ls -l'"))
    }

    @Test fun lasAppsSeAbrenPorSuNombre() {
        for (l in listOf("maps", "Maps", "Home Assistant", "@maps", "watch")) assertEquals(l, Target.APP, to(l))
        assertEquals("con argumentos es el programa", Target.LINUX, to("watch -n1 date"))
        assertEquals("«sl» es el tren, no Slack", Target.LINUX, to("sl"))
    }

    @Test fun losAliasValenParaLasDosPartes() {
        assertEquals("htop", command("m"))
        assertEquals("ls --color -lah /tmp", command("l /tmp"))
        assertEquals("ping -c 2 'a b'", command("par 'a b'"))
        assertEquals("sin bucles", "ls --color -l", command("ls -l"))
        assertEquals(Target.LAUNCHER, to("casa"))
    }

    @Test fun lasTuberiasUsanLosFiltrosDeDebian() {
        assertEquals(Target.LINUX, to("lsapps | grep maps"))
        assertEquals(Target.LINUX, to("battery > /tmp/b"))
        assertEquals(Target.LINUX, to("open maps && htop"))
        assertEquals(Target.LAUNCHER, to("lsapps 'a | b'"))
        assertFalse(RealLinux.shellSyntax("open \"a & b\""))
        assertTrue(RealLinux.shellSyntax("open \"$(cat x)\""))
    }

    @Test fun elColorDeLaLineaDiceLoMismo() {
        fun r(l: String) = LineRouter.route(l, { registry.find(it) != null }, { it == "ls" }, realLinux = true).target
        for (l in listOf("htop", "history", "red dns x.com", "hostname", "ls")) assertEquals(l, Target.LINUX, r(l))
        for (l in listOf("open maps", "red", "hostname movil", "lsapps")) assertEquals(l, Target.LAUNCHER, r(l))
    }

    @Test fun loUltimoEscritoSeRepiteConExclamaciones() {
        for (l in listOf("!!", "sudo !!", "!-2", "cd !$")) assertTrue(l, HistoryExpansion.isRecent(l))
        for (l in listOf("!ls", "!42", "echo hola!", "a!=b")) assertFalse(l, HistoryExpansion.isRecent(l))
    }

    @Test fun losProgramasDeDebianSeProponenDetrasDeLoPropio() {
        val own = listOf("lsapps", "history", "help")
        fun s(t: String) = Suggester.suggest(t, own, emptyList(), emptyList(), 20, programs = RealLinux.PROGRAMS)
        assertEquals(listOf("lsapps", "ls", "lsblk", "lscpu", "lsof"), s("ls"))
        assertEquals("htop", Suggester.predict("hto", own, emptyList(), emptyList(), programs = RealLinux.PROGRAMS))
        // Con una letra solo salen las órdenes propias.
        assertTrue(s("h").none { it == "htop" || it == "host" })
    }
}
