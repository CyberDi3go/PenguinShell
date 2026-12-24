/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** fase 1: clear en una sola transición, solo Debian, insets reales; perfiles y límites de proot. */
class R37CoreTest {
    private fun src(rel: String) = File("src/main/java/org/nivoshell/penguinshell/$rel").readText()
    private fun full(rel: String) = File("src/full/java/org/nivoshell/penguinshell/$rel")

    @Test fun visibilidadRealDelTecladoEnTodoElTerminal() {
        val ts = src("ui/terminal/TerminalScreen.kt")
        assertFalse(ts.contains("rememberUpdatedState(WindowInsets.ime.getBottom(LocalDensity.current) > 0)"))
        assertTrue(ts.contains("BottomInsetPolicy.effectiveImeBottom("))
    }

    @Test fun soloDebianEnElApk() {
        val spec = full("full/linux/RootfsSpec.kt").readText()
        assertFalse(spec.contains("UBUNTU") || spec.contains("FEDORA") || spec.contains("OCI_TAR_XZ") || spec.contains("DNF("))
        assertFalse(full("full/linux/OciImage.kt").exists())
        assertFalse(File("build.gradle.kts").readText().contains("tukaani"))
        assertEquals(setOf("debian"), BackupRules.ALLOWED_DISTROS)
        assertFalse(CommandCompleter::class.java.name.isEmpty())
        val boot = full("full/linux/Bootstrap.kt").readText()
        assertFalse(boot.contains("ubuntu") || boot.contains("yum.repos") || boot.contains("dnf"))
        assertFalse(src("core/CommandDocs.kt").contains("linux distro"))
    }

    @Test fun perfilesDePaquetesRealesDeDebian() {
        val s = LinuxProfiles.script()
        assertTrue(s.startsWith("#!/bin/sh"))
        for (p in LinuxProfiles.ALL) assertTrue(s.contains("  ${p.name}) P=\""))
        assertTrue(LinuxProfiles.SYSADMIN.packages.containsAll(listOf("openssh-client", "rsync", "git", "tmux", "jq", "dnsutils", "nmap")))
        assertTrue(s.contains("apt-get install -y --no-install-recommends"))
        assertEquals("tl-setup sysadmin", LinuxProfiles.SYSADMIN.command())
        assertTrue(LinuxProfiles.listing().contains("sysadmin"))
 // Ningún nombre raro llega al shell.
        assertTrue(LinuxProfiles.ALL.flatMap { it.packages }.all { Regex("[a-z0-9][a-z0-9.+-]*").matches(it) })
    }

    @Test fun limitesDeProotClaros() {
        val t = LinuxLimits.TEXT
        assertTrue(t.contains("systemd") && t.contains("1024") && t.contains("root real"))
        val s = LinuxLimits.script()
        assertTrue(s.startsWith("#!/bin/sh"))
        assertEquals(LinuxLimits.LINES.size, Regex("printf '%s\\\\n' ").findAll(s).count())
    }

    @Test fun linuxSeParaYArrancaEnSilencio() {
        val n = org.nivoshell.penguinshell.ui.linux.LinuxNotices
        assertEquals(null, n.stopNotice(crashed = false)) // inactividad, exit, cierre: nada en el terminal
        assertEquals(n.STOPPED, n.stopNotice(crashed = true))
        val vm = src("ui/TerminalViewModel.kt")
        assertTrue(vm.contains("LinuxEvent.StartingSlow -> Unit"))
        assertFalse(vm.contains("appendSystem(org.nivoshell.penguinshell.ui.linux.LinuxNotices.STARTING)"))
 // Nunca se para por inactividad con procesos del usuario vivos (tmux, ssh, descargas…).
        val busy = IdlePolicy.Snapshot(10_000_000L, 0L, 0L, 1, true, 1)
        assertFalse(IdlePolicy.shouldStop(busy))
        assertTrue(IdlePolicy.shouldStop(busy.copy(extraProcesses = 0)))
    }

    @Test fun elPromptNoPintaCodigosDeSalida() {
        val il = src("ui/terminal/InputLine.kt")
        assertFalse(il.contains("append(ExitCodeFormat.badge("))
        assertTrue(il.contains("ExitCodeFormat.symbolIndex("))
        assertFalse(org.nivoshell.penguinshell.core.PromptFormat.ps1("android", false).contains("\$?"))
    }

 // ---- fase 2: animaciones
    @Test fun temaConFundidoCruzadoEnFaseDeDibujo() {
        val app = src("ui/TerminalApp.kt")
        assertTrue(app.contains("drawRect(themeBg.value, alpha = v)"))
        assertTrue(app.contains("drawBehind { drawRect(color.value) }"))
        assertTrue(ThemeFx.VEIL_MS in 200..400 && ThemeFx.VEIL_START in 0.5f..1f)
    }

 // ---- fase 3: temas
    @Test fun conservaClasicosYOledYExtiendeElCatalogo() {
        val t = org.nivoshell.penguinshell.ui.theme.TerminalThemes
        assertEquals(listOf("carbon", "amber-crt", "green-crt"), t.ids.take(3))
        assertEquals(7, t.all.drop(3).count { it.background==androidx.compose.ui.graphics.Color.Black })
        assertEquals(41, t.all.size)
        for (th in t.all.take(10).drop(1)) assertEquals(th.id, androidx.compose.ui.graphics.Color(0xFF000000), th.background)
        for (th in t.all) for (c in listOf(th.foreground, th.prompt, th.error)) {
            assertTrue(th.id, org.nivoshell.penguinshell.ui.theme.ThemeContrast.ratio(c, th.background) >= 4.5)
        }
 // Migración: renombrados a su nombre nuevo; retirados al de por defecto; ninguno se muestra.
        assertEquals("carbon", t.byId("minimal").id); assertEquals("amber-crt", t.byId("amber").id); assertEquals("green-crt", t.byId("phosphor").id)
        for (old in t.RETIRED_IDS) { assertEquals(old, t.DEFAULT_ID, t.byId(old).id); assertFalse(old, old in t.ids) }
    }

 // ---- fase 4: Linux como PC
    @Test fun urlsPulsablesSoloHttp() {
        val t = "see https://debian.org/doc. and (http://x.io/a_(b)) or file:///etc/passwd javascript:alert(1)"
        val u = UrlSpans.find(t).map { it.url }
        assertEquals(listOf("https://debian.org/doc", "http://x.io/a_(b)"), u)
        val s = UrlSpans.find(t).first(); assertEquals("https://debian.org/doc", t.substring(s.start, s.end))
        assertTrue(UrlSpans.find("no urls here").isEmpty())
        assertTrue(UrlSpans.find("https://").isEmpty())
        assertTrue(src("ui/terminal/TerminalScreen.kt").contains("runCatching { uriHandler.openUri(it.url) }"))
    }

    @Test fun limitesDeProotDocumentados() {
        val txt = LinuxLimits.TEXT
        for (k in listOf("systemd", "1024", "root", "/mnt/shared")) assertTrue(k, txt.contains(k))
    }
}
