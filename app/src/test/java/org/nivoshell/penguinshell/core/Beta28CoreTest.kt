/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import org.nivoshell.penguinshell.data.ConfigSchema
import org.nivoshell.penguinshell.ui.components.BackgroundGestures
import org.nivoshell.penguinshell.ui.components.OutputLongPress
import org.nivoshell.penguinshell.ui.components.TwoFingerHold
import org.nivoshell.penguinshell.ui.terminal.ExitCodeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** pegar, copiar línea, paleta con 2 dedos, `!!`/`!$`, código de salida en el prompt. */
class R28CoreTest {
 // ---- pegar
    @Test fun pegarLimpiaYNuncaEjecuta() {
        assertEquals("ls -la /tmp", PasteRules.sanitize("ls -la\n/tmp\n"))
        assertEquals("a b", PasteRules.sanitize("a\r\n\tb"))
        assertEquals("rm x", PasteRules.sanitize("rm\u0000 x\u0007"))
        assertNull(PasteRules.sanitize(null))
        assertNull(PasteRules.sanitize("  \n "))
        assertEquals(PasteRules.MAX_CHARS, PasteRules.sanitize("x".repeat(10_000))!!.length)
 // Sin saltos de línea: pegar nunca puede lanzar dos órdenes.
        assertTrue('\n' !in PasteRules.sanitize("a\nb\nc")!! && '\r' !in PasteRules.sanitize("a\rb")!!)
    }

    @Test fun pegarInsertaEnElCursorOSustituyeLaSeleccion() {
        assertEquals("abXYcd" to 4, PasteRules.insert("abcd", 2, 2, "XY"))
        assertEquals("aXYd" to 3, PasteRules.insert("abcd", 3, 1, "XY"))
        assertEquals("XY" to 2, PasteRules.insert("", 0, 0, "XY"))
        assertEquals("abcdXY" to 6, PasteRules.insert("abcd", 99, 99, "XY"))
    }

 // ---- pulsación larga
    @Test fun unDedoCopiaLaSalidaYLaLineaPegaYEnPantallaCompletaNada() {
        assertEquals(OutputLongPress.Target.OUTPUT, OutputLongPress.target(100f, 800f, false))
        assertEquals(OutputLongPress.Target.LINE, OutputLongPress.target(800f, 800f, false))
        assertEquals(OutputLongPress.Target.LINE, OutputLongPress.target(1500f, 800f, false))
        assertEquals(OutputLongPress.Target.NONE, OutputLongPress.target(100f, 800f, true))
    }

    @Test fun gestureHoldPorDefectoCopyYPaletteAntiguoPasaACopy() {
        assertEquals("copy", ConfigSchema.find("gesture-hold")!!.default())
        assertEquals("copy", ConfigSchema.find("gesture-hold")!!.parse("palette"))
        assertEquals("clear", ConfigSchema.find("gesture-hold")!!.parse("CLEAR"))
        assertNull(ConfigSchema.find("gesture-hold")!!.parse("bogus"))
        var out = ""
        BackgroundGestures.run("copy", onClear = { out = "clear" }, onCopy = { out = "copy" })
        assertEquals("copy", out)
        assertTrue(BackgroundGestures.longPressEnabled("copy"))
    }

    @Test fun dosDedosQuietosSonPaletaYSiSeMuevenOSonTresNo() {
        val slop = 8f
        assertEquals(TwoFingerHold.Verdict.WAIT, TwoFingerHold.verdict(1, 0f, slop))
        assertEquals(TwoFingerHold.Verdict.HOLDING, TwoFingerHold.verdict(2, 3f, slop))
        assertEquals(TwoFingerHold.Verdict.CANCEL, TwoFingerHold.verdict(2, 40f, slop)) // pellizco
        assertEquals(TwoFingerHold.Verdict.CANCEL, TwoFingerHold.verdict(3, 0f, slop)) // pánico
    }

    @Test fun ayudaDeGestosHablaDeLaPaletaConDosDedosYDelBackDeEmergencia() {
        val t = GestureHelp.text()
        assertTrue(t, "hold 2 fingers: settings and palette" in t)
        assertTrue("copy it" in t)
        assertTrue("paste" in t)
        assertTrue("jump to the end" in t)
        assertTrue("SIGKILL" in t)
        assertTrue("2-finger hold: palette and settings" in GestureMap.LEGEND[0])
        assertTrue("clear the command line" in t)
        assertTrue("clear the line" in GestureMap.LEGEND[0])
        assertTrue("clears the command line" in GestureHelp.start().joinToString("\n"))
    }

    @Test fun gestoYOrdenUsanElMismoPanelDeAjustes() {
        val ui = java.io.File("src/main/java/org/nivoshell/penguinshell/ui/TerminalApp.kt").readText()
        assertTrue(ui.contains("screen == Screen.Settings || screen == Screen.Palette"))
        assertEquals(1, ui.split("StudioScreen(").size - 1)
        assertFalse(ui.contains("CommandPalette("))
        assertFalse(ui.contains("SettingsScreen("))
    }

    @Test fun deslizarDerechaOTabSoloRellenaLaAppNuncaLaAbre() {
        val simple = AppGhost.Ghost(AppMatcher.App("WhatsApp", "com.whatsapp"), "sapp")
        val spaced = AppGhost.Ghost(AppMatcher.App("PS App", "com.ps.app"), " App")
 // solo el nombre exacto, nunca el prefijo `open`.
        assertEquals("WhatsApp", AcceptSuggestion.appLine(simple))
        assertEquals("PS App", AcceptSuggestion.appLine(spaced))
        assertTrue(!AcceptSuggestion.appLine(simple).startsWith("open "))
 // Tocar una sugerencia `open <app>` (la orden) sigue siendo otro gesto.
        assertTrue(GestureMap.onSuggestionTap("open WhatsApp", { false }) is GestureMap.Tap.Run)
    }

 // ---- !! y !$
    private val hist = listOf("open Maps", "echo hola mundo")

    @Test fun bangBangYBangDolarEnCualquierSitio() {
        fun ex(l: String) = (HistoryExpansion.expand(l, hist) as HistoryExpansion.Result.Expanded).line
        assertEquals("echo hola mundo", ex("!!"))
        assertEquals("echo hola mundo | grep h", ex("!! | grep h"))
        assertEquals("echo mundo", ex("echo !$"))
        assertEquals("notes add mundo", ex("notes add !$"))
        assertEquals("sudo echo hola mundo", ex("sudo !!"))
        assertEquals("a mundo b mundo", ex("a !$ b !$"))
 // El `!$` al principio también (antes daba «event not found»).
        assertEquals("mundo", ex("!$"))
    }

    @Test fun bangNoSeExpandeEnComillasSimplesNiEscapadoNiSinHistorial() {
        assertEquals(HistoryExpansion.Result.None, HistoryExpansion.expand("echo '!!'", hist))
        assertEquals(HistoryExpansion.Result.None, HistoryExpansion.expand("echo \\!!", hist))
        assertEquals(HistoryExpansion.Result.None, HistoryExpansion.expand("echo hola!", hist))
        assertTrue(HistoryExpansion.expand("echo !$", emptyList()) is HistoryExpansion.Result.Fail)
        assertTrue(HistoryExpansion.expand("sudo !!", emptyList()) is HistoryExpansion.Result.Fail)
    }

 // ---- código de salida
    @Test fun elPromptNuncaMuestraNumerosDeSalida() {
 // no se muestra el [código]; solo el `$`/`#` cambia de color si falló.
        assertEquals("", ExitCodeFormat.badge(null))
        assertEquals("", ExitCodeFormat.badge(0))
        assertEquals("", ExitCodeFormat.badge(1))
        assertEquals("", ExitCodeFormat.badge(127))
        assertTrue(ExitCodeFormat.failed(1)); assertTrue(!ExitCodeFormat.failed(0)); assertTrue(!ExitCodeFormat.failed(null))
        assertEquals(15, ExitCodeFormat.symbolIndex("user@android:~ \$ "))
        assertEquals(14, ExitCodeFormat.symbolIndex("root@android:~# "))
        assertEquals(-1, ExitCodeFormat.symbolIndex("> "))
    }

 // ---- haptic y temas
    @Test fun hapticActivadoPorDefectoYSeApagaConSet() {
        val k = ConfigSchema.find("haptic")!!
        assertEquals("on", k.default()) // activado por defecto
        assertEquals("on", k.parse("ON"))
        assertNull(k.parse("maybe"))
        val on = k.set(org.nivoshell.penguinshell.api.TerminalSettings().copy(haptic = false), "on")
        assertTrue(on.haptic)
        assertTrue(org.nivoshell.penguinshell.api.TerminalSettings().haptic)
    }

    @Test fun gruvboxYCatppuccinMochaExistenYSonAAsobreNegro() {
        for (id in listOf("matrix", "blaze")) { // gruvbox/catppuccin retirados
            assertTrue(id, org.nivoshell.penguinshell.ui.theme.TerminalThemes.contains(id))
        }
        val black = androidx.compose.ui.graphics.Color(0xFF000000)
        for (t in listOf(org.nivoshell.penguinshell.ui.theme.TerminalThemes.Matrix, org.nivoshell.penguinshell.ui.theme.TerminalThemes.Blaze)) {
            assertEquals(black, t.background)
            for (c in listOf(t.foreground, t.prompt, t.cursor, t.error, t.dim)) {
                assertTrue("${t.id}", org.nivoshell.penguinshell.ui.theme.ThemeContrast.ratio(c, t.background) >= 4.5)
            }
        }
    }
}
