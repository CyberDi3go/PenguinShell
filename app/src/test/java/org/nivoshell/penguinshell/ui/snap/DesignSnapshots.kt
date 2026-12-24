/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.snap

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.TextFieldValue
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.ui.LineKind
import org.nivoshell.penguinshell.ui.TermLine
import org.nivoshell.penguinshell.ui.fastfetch.DeviceInfo
import org.nivoshell.penguinshell.ui.fastfetch.FastfetchFormatter
import org.nivoshell.penguinshell.ui.palette.CommandPalette
import org.nivoshell.penguinshell.ui.settings.SettingsScreen
import org.nivoshell.penguinshell.ui.settings.SettingsUi
import org.nivoshell.penguinshell.ui.terminal.TerminalActions
import org.nivoshell.penguinshell.ui.terminal.TerminalContent
import org.nivoshell.penguinshell.ui.terminal.TerminalUiState
import org.nivoshell.penguinshell.ui.theme.TerminalTheme
import org.nivoshell.penguinshell.ui.theme.TerminalThemes
import org.junit.Rule
import org.junit.Test

/**
 * Capturas del diseño 1.1.0 para el visto bueno (Paparazzi, sin emulador).
 * Datos de ejemplo; el texto real de las órdenes lo da el motor de LÓGICA.
 * Generar: ./gradlew :app:recordPaparazziDebug --tests '*DesignSnapshots*'
 */
class DesignSnapshots {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = PHONE,
        theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false,
        useDeviceResolution = true,
        maxPercentDifference = 0.1,
    )

    @Test fun t01_vacia_oscuro() = shot { Term(lines = emptyList()) }

    // t02_primer_arranque retirado: el arranque ya sale vacío (igual que t01), sin leyenda de gestos.

    @Test fun t03_escribiendo_app() = shot {
        Term(
            lines = listOf(cmd("battery"), out("batería: 84 % · descargando · 31 °C")),
            input = "tel",
            suggestions = listOf("open Telegram"),
            prediction = "telegram",
        )
    }

    @Test fun t04_salidas_primero_y_varias_apps() = shot {
        Term(
            lines = listOf(cmd("battery"), out("batería: 84 % · descargando · 31 °C")),
            input = "a",
            suggestions = listOf("android", "alias", "apps", "open Agenda", "open Ajustes", "open Alarmas"),
            prediction = "android",
        )
    }

    @Test fun t05_fastfetch() = shot {
        val body = FastfetchFormatter.render(SAMPLE_DEVICE, DARK, columns = 41).lines()
        Term(lines = listOf(cmd("fastfetch")) + body.map { out(it, tight = true) })
    }

    /** Con letra pequeña (`set font 11`) el robot y los datos caben lado a lado, como en Termux. */
    @Test fun t05b_fastfetch_letra_11() = shot {
        val body = FastfetchFormatter.render(SAMPLE_DEVICE, DARK, columns = 56).lines()
        Term(lines = listOf(cmd("fastfetch")) + body.map { out(it, tight = true) }, fontSp = 11f)
    }

    @Test fun t06_paleta() = shot {
        CommandPalette(
            theme = DARK,
            favorites = listOf("Telegram", "Maps", "Cámara"),
            copyLine = "user@mobile:~$ battery",
            onPick = {},
            onBack = {},
            autoFocus = false,
        )
    }

    @Test fun t07_ajustes() = shot {
        SettingsScreen(DARK, SETTINGS_UI, onWrite = {}, onEmergencyExit = {}, onBack = {})
    }

    private fun log(): List<TermLine> = listOf(cmd("journalctl -n 60")) + (1..60).map {
        out(if (it % 7 == 0) "12:%02d nginx[812]: Error al leer /srv/web/$it: permiso denegado".format(it) else "12:%02d sshd[640]: conexión aceptada desde 10.0.0.$it".format(it))
    }

    @Test fun t09_buscar_en_la_salida() = shot {
        val lines = log()
        val hits = lines.filter { "Error" in it.text }.map { it.id }
        // La vista previa no abre el teclado: aquí no hay hilo de entrada de Android.
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
            Term(lines, find = org.nivoshell.penguinshell.ui.terminal.FindState("error", hits, 1),
                listState = androidx.compose.foundation.lazy.rememberLazyListState(8))
        }
    }

    @Test fun t09_volver_al_final() = shot {
        Term(log(), input = "df")
        Box(Modifier.fillMaxSize().padding(bottom = 60.dp), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
            org.nivoshell.penguinshell.ui.terminal.BelowPill(128, DARK) {}
        }
    }

    @Test fun t08_tema_claro() = shot(LIGHT) {
        Term(
            theme = LIGHT,
            lines = listOf(cmd("battery"), out("batería: 84 % · descargando · 31 °C"), cmd("open maps"), out("abriendo Maps…")),
            input = "fa",
            suggestions = listOf("fastfetch", "fav"),
            prediction = "fastfetch",
        )
    }

    @Test fun t09_importar_config() = shot {
        // Textos reales del diff de LÓGICA (config import).
        Term(
            lines = listOf(
                cmd("config import"),
                out("el archivo: 4 cambio(s):"),
                out("  theme: green → minimal"),
                out("  header: off → on"),
                out("  fav: [Telegram] → [Telegram, Maps]"),
                out("  alias yt: (nuevo) → open youtube"),
                out("Pulsa Intro en la línea vacía (o escribe «config apply») para aplicar; cualquier otra orden lo cancela."),
            ),
            confirm = "Intro para aplicar 4 cambio(s)",
        )
    }

    @Test fun t10_terminal_sin_marco_zoom_maximo() = shot {
        Term(lines = emptyList(), prompt = "user@android:~ $ ", input = "x", fontSp = 28f)
    }

    /** 2.0.0-alpha1: sesión Linux (salida de ejemplo pasada por el mismo filtro ANSI que la app). */
    @Test fun t11_sesion_linux() = shot {
        val raw = "\u001b]0;root@localhost: ~\u0007Debian GNU/Linux 12\r\n" +
            "root@localhost:~# \u001b[?2004hapt update\r\n\u001b[?2004l" +
            "Get:1 https://deb.debian.org/debian bookworm InRelease [151 kB]\r\n" +
            "Reading package lists... 50%\rReading package lists... Done\r\n" +
            "\u001b[01;32mroot@localhost\u001b[00m:\u001b[01;34m~\u001b[00m# "
        val chunk = org.nivoshell.penguinshell.ui.linux.SessionLineAssembler()
            .feed(org.nivoshell.penguinshell.ui.linux.AnsiStripper(markers = true).feed(raw))
        Term(
            lines = listOf(cmd("linux")) + chunk.completed.map { out(it) },
            prompt = chunk.current,
            input = "ls",
            linux = true,
        )
    }

    private fun shot(theme: TerminalTheme = DARK, content: @Composable () -> Unit) {
        paparazzi.snapshot {
            Box(Modifier.fillMaxSize().background(theme.background)) { content() }
        }
    }

    companion object {
        /** Pantalla de 6,1": 1080 × 2340 px, 420 dpi (~411 dp de ancho). */
        val PHONE = DeviceConfig.PIXEL_5.copy(xdpi = 420, ydpi = 420, density = com.android.resources.Density.create(420))
        val DARK: TerminalTheme = TerminalThemes.Minimo
        val LIGHT: TerminalTheme = org.nivoshell.penguinshell.ui.theme.TerminalThemes.Minimo.copy(id = "test-light", displayName = "Test Light", background = androidx.compose.ui.graphics.Color(0xFFFAFAF7), foreground = androidx.compose.ui.graphics.Color(0xFF1F2328), prompt = androidx.compose.ui.graphics.Color(0xFF000000), cursor = androidx.compose.ui.graphics.Color(0xFF8A8F96), error = androidx.compose.ui.graphics.Color(0xFF000000), dim = androidx.compose.ui.graphics.Color(0xFF6B6F76))
        const val PROMPT = "user@mobile:~$ "
        // Leyenda real del motor (una sola vez; `help gestos` la repite).
        private var id = 0L
        fun cmd(t: String) = TermLine(id++, t, LineKind.Command, PROMPT)
        fun out(t: String, tight: Boolean = false) = TermLine(id++, t, LineKind.Output, tight = tight)
        fun sys(t: String) = TermLine(id++, t, LineKind.System)

        val SAMPLE_DEVICE = DeviceInfo(
            user = "user", host = "mobile",
            androidVersion = "15", sdkInt = 35,
            model = "SM-X200", manufacturer = "acme", device = "dm1q",
            kernel = "6.1.75-android14",
            uptimeMillis = (2 * 24 * 60 + 5 * 60 + 12) * 60_000L,
            batteryPercent = 84,
            ramUsedBytes = 5_480_000_000L, ramTotalBytes = 7_740_000_000L,
            storageUsedBytes = 118_000_000_000L, storageTotalBytes = 238_000_000_000L,
            resolution = "1080x2340", launcherVersion = "1.1.0", themeName = "minimal",
            packages = 48, shell = "PenguinShell", cpu = "SM8550",
        )
        val SETTINGS_UI = SettingsUi(
            settings = TerminalSettings(user = "user", host = "mobile", themeId = "minimal", fontSizeSp = 15f, favorites = listOf("Telegram", "Maps", "Cámara")),
            wrap = true,
            header = false,
        )
    }
}

@Composable
internal fun Term(
    lines: List<TermLine>,
    theme: TerminalTheme = TerminalThemes.Minimo,
    input: String = "",
    suggestions: List<String> = emptyList(),
    prediction: String? = null,
    confirm: String? = null,
    fontSp: Float = 15f,
    prompt: String = DesignSnapshots.PROMPT,
    linux: Boolean = false,
    find: org.nivoshell.penguinshell.ui.terminal.FindState? = null,
    listState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
) {
    TerminalContent(
        listState = listState,
        state = TerminalUiState(
            lines = lines,
            prompt = prompt,
            input = TextFieldValue(input, TextRange(input.length)),
            suggestions = suggestions,
            prediction = prediction,
            confirm = confirm,
            linux = linux,
            find = find,
        ),
        theme = theme,
        fontSizeSp = fontSp,
        actions = TerminalActions(),
        blinkCursor = false,
    )
}
