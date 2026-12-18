/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.api.DistroInfo
import io.github.cyberdi3go.penguinshell.api.LinuxStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** panel de estado, selector según `LinuxProvider.distros()` y confirmaciones. */
class F3F4UiTest {

    @Test fun statusSummaryFormatsInstalledAndEmptyStates() {
        val off = LinuxStatusSummary.from(null, sessionRunning = false)
        assertEquals("Not installed", off.distroLabel)
        assertEquals("Unavailable", off.networkLabel)
        assertEquals("—", off.diskLabel)

        val st = LinuxStatus(user = "user", networkOn = true, usedBytes = 52_428_800L, distro = "Debian", version = "13.8")
        val on = LinuxStatusSummary.from(st, sessionRunning = true)
        assertEquals("user", on.userLabel)
        assertEquals("On", on.networkLabel)
        assertEquals("50.0 MB", on.diskLabel)
        assertEquals("Debian 13.8", on.distroLabel)
        assertEquals("Running", on.sessionLabel)
    }

    @Test fun byteFormattingHandlesUnits() {
        assertEquals("0 B", LinuxStatusSummary.formatBytes(0))
        assertEquals("512 B", LinuxStatusSummary.formatBytes(512))
        assertEquals("2 KB", LinuxStatusSummary.formatBytes(2048))
        assertEquals("1.5 MB", LinuxStatusSummary.formatBytes(1_572_864))
        assertEquals("1.00 GB", LinuxStatusSummary.formatBytes(1_073_741_824))
    }

    @Test fun distroListMirrorsProviderOutputAndDoesNotInventEntries() {
        val infos = listOf(
            DistroInfo(id = "debian", name = "Debian", installed = true, active = true, sizeBytes = 52_428_800L),
            DistroInfo(id = "ubuntu", name = "Ubuntu", installed = false, active = false, sizeBytes = 0L),
        )
        val items = DistroUiModel.from(infos)
        assertEquals(listOf("debian", "ubuntu"), items.map { it.id })
        assertEquals("Debian", items[0].name)
        assertTrue(items[0].installed && items[0].active)
        assertEquals("50.0 MB", items[0].sizeLabel)
        assertFalse(items[1].installed || items[1].active)
        assertEquals("", items[1].sizeLabel)
        assertEquals(emptyList<DistroItem>(), DistroUiModel.from(emptyList()))
    }

    @Test fun dangerPromptSafeDefaultIsCancel() {
        val p = DangerPrompt("rm -rf /", "Targets root filesystem")
        assertEquals("Cancel", p.defaultAction)
    }

    @Test fun commandGuardAsksOnlyOnVisiblePrompt() {
        val reason = CommandGuard.reason("rm -rf /", hiddenOrRaw = false)
        assertEquals("Deletes the whole system or your home.", reason)
        assertNull(CommandGuard.reason("rm -rf /", hiddenOrRaw = true))
        assertNull(CommandGuard.reason("ls -l", hiddenOrRaw = false))
        assertNull(CommandGuard.reason("   ", hiddenOrRaw = false))
    }

    @Test fun commandGuardExpandeHistoriaAntesDeEvaluar() {
        val hist = listOf("ls /tmp", "rm -rf /")
        assertEquals("Deletes the whole system or your home.", CommandGuard.reason("!!", hiddenOrRaw = false, history = hist))
        assertEquals("Deletes the whole system or your home.", CommandGuard.reason("sudo !!", hiddenOrRaw = false, history = hist))
 // !$ con una orden peligrosa en la última palabra.
        val hist2 = listOf("echo /", "rm -rf /")
        assertNotNull(CommandGuard.reason("sudo rm -rf !$", hiddenOrRaw = false, history = listOf("echo /")))
        assertNull(CommandGuard.reason("!!", hiddenOrRaw = false, history = listOf("ls /tmp")))
        assertNull(CommandGuard.reason("!!", hiddenOrRaw = true, history = hist))
        assertNull(CommandGuard.reason("!!", hiddenOrRaw = false, history = emptyList())) // event not found: no se evalúa como peligrosa
    }
}
