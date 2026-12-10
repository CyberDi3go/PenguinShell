/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.fastfetch

import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FastfetchFormatterTest {

    private val info = DeviceInfo(
        user = "user", host = "mobile",
        androidVersion = "15", sdkInt = 35,
        model = "SM-X200", manufacturer = "acme", device = "dm1q",
        kernel = "6.1.75-android14",
        uptimeMillis = (2 * 24 * 60 + 5 * 60 + 12) * 60_000L,
        ramUsedBytes = 5_480_000_000L, ramTotalBytes = 7_740_000_000L,
        packages = 48, shell = "PenguinShell", cpu = "SM8550",
    )

    @Test fun logoIsNeofetchAndroid() {
        // Arte de neofetch (MIT) tal cual, igual que recursos/ascii/android-neofetch.txt.
        assertEquals(18, FastfetchFormatter.LOGO.size)
        assertEquals(32, FastfetchFormatter.LOGO_WIDTH)
        assertEquals("         -o          o-", FastfetchFormatter.LOGO.first())
        assertEquals("          oNMm-  -mMNs", FastfetchFormatter.LOGO.last())
        assertEquals("      `dMMm:NMMMMMMN:mMMd`", FastfetchFormatter.LOGO[3])
        assertEquals(6, FastfetchFormatter.LOGO_SMALL.size)
        assertEquals(" /    O     O    \\", FastfetchFormatter.LOGO_SMALL[3])
    }

    @Test fun onlyColourIsTheRobotGreen() {
        val text = FastfetchFormatter.render(info, TerminalThemes.Minimo, columns = 80)
        val colours = Regex("38;2;(\\d+;\\d+;\\d+)").findAll(text).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("61;220;132", "212;212;212"), colours)
        assertFalse(text.contains("\u001B[4")) // sin fondos de color (barra ANSI)
        assertFalse(text.contains("\u001B[10"))
    }

    @Test fun labelsAndLayoutWide() {
        val text = FastfetchFormatter.render(info, TerminalThemes.Minimo, columns = 80)
        val plain = text.replace(Regex("\u001B\\[[0-9;]*m"), "")
        for (label in listOf("OS", "Host", "Kernel", "Uptime", "Packages", "Shell", "CPU", "Memory")) {
            assertTrue(label, plain.contains(label))
        }
        // 1.2.0: sin título usuario@equipo ni raya.
        assertFalse(plain.contains("user@"))
        assertFalse(plain.lines().any { it.trim().matches(Regex("-{4,}")) })
        // Lado a lado: los datos comparten línea con el robot.
        val osLine = plain.lineSequence().first { it.contains("OS:") }
        assertTrue(osLine.substringBefore("OS:").isNotBlank())
    }

    @Test fun stacksWhenNarrow() {
        val text = FastfetchFormatter.render(info, TerminalThemes.Minimo, columns = 40)
        val plain = text.replace(Regex("\u001B\\[[0-9;]*m"), "")
        val lines = plain.lines()
        val os = lines.indexOfFirst { it.startsWith("OS:") }
        // Los datos van justo debajo del robot, sin línea en blanco ni título.
        assertTrue(os > 0)
        assertTrue(lines[os - 1].isNotBlank())
        assertFalse(plain.contains("user@"))
    }

    @Test fun greenTruecolorOnDarkTheme() {
        val text = FastfetchFormatter.render(info, TerminalThemes.Minimo, columns = 41)
        // #3DDC84 = 61,220,132
        assertTrue(text.contains("38;2;61;220;132"))
        assertFalse(text.contains("38;2;28;122;70")) // green of the light theme
    }

    @Test fun darkGreenOnLightTheme() {
        val text = FastfetchFormatter.render(info, io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes.Minimo.copy(id = "test-light", displayName = "Test Light", background = androidx.compose.ui.graphics.Color(0xFFFAFAF7), foreground = androidx.compose.ui.graphics.Color(0xFF1F2328), prompt = androidx.compose.ui.graphics.Color(0xFF000000), cursor = androidx.compose.ui.graphics.Color(0xFF8A8F96), error = androidx.compose.ui.graphics.Color(0xFF000000), dim = androidx.compose.ui.graphics.Color(0xFF6B6F76)), columns = 41)
        // #1C7A46 = 28,122,70
        assertTrue(text.contains("38;2;28;122;70"))
        assertFalse(text.contains("38;2;61;220;132"))
    }

    @Test fun showsBatteryDiskAndExtrasWhenAvailable() {
        val info = DeviceInfo(
            user = "u", host = "h", androidVersion = "16", sdkInt = 36, model = "SM-X100", manufacturer = "acme",
            batteryPercent = 80, charging = true, storageUsedBytes = 100L shl 30, storageTotalBytes = 256L shl 30,
            resolution = "1440x3088", themeName = "Minimal", launcherVersion = "1.2.12",
        )
        val wide = FastfetchFormatter.infoRows(info).toMap()
        assertEquals("80 % (charging)", wide["Battery"])
        assertEquals("1440x3088", wide["Resolution"])
        assertEquals("PenguinShell 1.2.12", wide["Terminal"])
        assertEquals("100.0 GiB / 256.0 GiB (39 %)", wide["Disk (/data)"])
        val small = FastfetchFormatter.compactRows(info).toMap()
        assertEquals("100/256GiB", small["Disk"])
        val out = FastfetchFormatter.render(info, null, columns = 200)
        assertTrue(out.lines().all { FastfetchFormatter.visibleLength(it) <= 200 })
        val narrow = FastfetchFormatter.render(info.copy(batteryPercent = null), null, columns = 30)
        assertTrue(narrow.lines().all { FastfetchFormatter.visibleLength(it) <= 30 })
        assertTrue("Battery" !in narrow)
    }
}
