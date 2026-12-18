/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import android.view.HapticFeedbackConstants as H
import androidx.compose.ui.graphics.Color
import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import io.github.cyberdi3go.penguinshell.core.HapticPolicy.Kind
import io.github.cyberdi3go.penguinshell.data.ConfigParser
import io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl
import io.github.cyberdi3go.penguinshell.ui.terminal.HistoryCursor
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes
import io.github.cyberdi3go.penguinshell.ui.theme.ThemeContrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** háptica (política y migración), temas AA/AMOLED, splash negro, textos sin jerga técnica. */
class R30CoreTest {
    @Test fun historialUsaClockTickEnTodasLasApis() {
        for (sdk in listOf(29, 30, 34)) {
            assertEquals(listOf(HapticPolicy.Pulse(H.CLOCK_TICK)), HapticPolicy.pulses(Kind.HistoryStep, true, sdk))
        }
    }

    @Test fun ejecutarUsaConfirmYEnApisViejasContextClick() {
        assertEquals(listOf(HapticPolicy.Pulse(H.CONFIRM)), HapticPolicy.pulses(Kind.Execute, true, 30))
        assertEquals(listOf(HapticPolicy.Pulse(H.CONFIRM)), HapticPolicy.pulses(Kind.Execute, true, 35))
        assertEquals(listOf(HapticPolicy.Pulse(H.CONTEXT_CLICK)), HapticPolicy.pulses(Kind.Execute, true, 29))
    }

    @Test fun elTopeDelHistorialEsDistintoDelPaso() {
        assertEquals(listOf(HapticPolicy.Pulse(H.REJECT)), HapticPolicy.pulses(Kind.HistoryEdge, true, 30))
        val old = HapticPolicy.pulses(Kind.HistoryEdge, true, 29) // doble tick suave
        assertEquals(2, old.size)
        assertTrue(old[1].delayMs > 0)
        for (sdk in listOf(29, 30)) {
            assertNotEquals(HapticPolicy.pulses(Kind.HistoryStep, true, sdk), HapticPolicy.pulses(Kind.HistoryEdge, true, sdk))
        }
    }

    @Test fun conHapticOffNoVibraNada() {
        for (k in Kind.values()) for (sdk in listOf(29, 30, 34)) assertTrue(HapticPolicy.pulses(k, false, sdk).isEmpty())
    }

    @Test fun nuncaSeUsanFlagsDeForzado() {
 // Las pulsaciones son solo constantes: la UI llama a performHapticFeedback(constante) sin flags,
 // así que se respeta el ajuste del sistema. Ninguna constante es de «ignorar ajustes».
        for (k in Kind.values()) for (sdk in listOf(29, 30)) {
            for (p in HapticPolicy.pulses(k, true, sdk)) assertTrue(p.constant in 0..30)
        }
    }

    @Test fun topeDelHistorialSegunElCursorReal() {
        val h = listOf("a", "b", "c")
        val c = HistoryCursor()
        assertEquals(Kind.HistoryEdge, HapticPolicy.historyKind(false, c.index, h.size)) // ↓ sin haber subido
        assertEquals(Kind.HistoryEdge, HapticPolicy.historyKind(true, c.index, 0))      // ↑ sin historial
        assertEquals(Kind.HistoryStep, HapticPolicy.historyKind(true, c.index, h.size))
        c.prev(h, ""); c.prev(h, ""); c.prev(h, "")
        assertEquals(0, c.index)
        assertEquals(Kind.HistoryEdge, HapticPolicy.historyKind(true, c.index, h.size)) // ya en la más antigua
        assertEquals(Kind.HistoryStep, HapticPolicy.historyKind(false, c.index, h.size))
    }

    @Test fun hapticVieneActivadoPorDefecto() {
        assertTrue(TerminalSettings().haptic)
    }

    @Test fun migracionUnaSolaVez() {
 // Tenía off por el valor antiguo y aún no migrado → on, y se marca.
        assertEquals(true to true, HapticMigration.apply(stored = false, alreadyMigrated = false))
        assertEquals(true to true, HapticMigration.apply(stored = true, alreadyMigrated = false))
 // Ya migrado: si lo apagó a mano, se respeta y no se vuelve a tocar.
        assertEquals(false to false, HapticMigration.apply(stored = false, alreadyMigrated = true))
        assertEquals(true to false, HapticMigration.apply(stored = true, alreadyMigrated = true))
    }

    @Test fun setHapticOffSigueFuncionandoYSeGuarda() {
        val off = TerminalSettings().copy(haptic = false)
        val text = ConfigParser.render(off)
        assertTrue(text.contains("haptic = off"))
        val back = (ConfigParser.parse(text.toByteArray()) as ConfigParser.Result.Ok).parsed.applyTo(TerminalSettings())
        assertFalse(back.haptic)
        val on = (ConfigParser.parse(ConfigParser.render(TerminalSettings()).toByteArray()) as ConfigParser.Result.Ok).parsed.applyTo(TerminalSettings().copy(haptic = false))
        assertTrue(on.haptic)
    }

    @Test fun temasAmoledNegroPuroYContrasteAA() {
        for (id in SettingsStoreImpl.THEMES) {
            val t = TerminalThemes.byId(id)
            if (id.endsWith("-oled") || id == "green-crt") {
                assertEquals("$id fondo", Color(0xFF000000), t.background)
            }
            assertTrue("$id foreground", ThemeContrast.ratio(t.foreground, t.background) >= 4.5)
            assertTrue("$id prompt", ThemeContrast.ratio(t.prompt, t.background) >= 4.5)
            assertTrue("$id error ${ThemeContrast.ratio(t.error, t.background)}", ThemeContrast.ratio(t.error, t.background) >= 4.5)
            assertTrue("$id suggestion", ThemeContrast.ratio(t.suggestion, t.background) >= 3.0)
        }
    }

    @Test fun elSplashDelSistemaEsNegro() {
        val f = File("src/main/res/values-v31/themes.xml")
        val x = f.readText()
        assertTrue(x.contains("windowSplashScreenBackground\">@android:color/black"))
        assertTrue(File("src/main/res/values/themes.xml").readText().contains("windowBackground\">@android:color/black"))
    }

    @Test fun lasAyudasHablanDeLaHaptica() {
        assertTrue(GestureHelp.start().joinToString("\n").contains("set haptic off"))
        assertTrue(GestureHelp.start().first().startsWith("Welcome"))
    }
}
