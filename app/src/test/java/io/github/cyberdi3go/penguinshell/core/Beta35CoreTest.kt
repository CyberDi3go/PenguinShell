/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import androidx.compose.ui.graphics.Color
import io.github.cyberdi3go.penguinshell.core.BottomPin.Snapshot
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes
import io.github.cyberdi3go.penguinshell.ui.theme.ThemeContrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** pegado al fondo, animaciones fluidas, 6 temas OLED, `lines` solo se muta vía mutateLines. */
class R35CoreTest {
    private fun src(rel: String) = File("src/main/java/io/github/cyberdi3go/penguinshell/$rel").readText()

    private fun snap(
        total: Int = 50, lastIdx: Int = 49, offset: Int = 700, size: Int = 60, end: Int = 760,
        scrolling: Boolean = false, back: Boolean = true,
    ) = Snapshot(total, lastIdx, offset, size, end, scrolling, back)

 // ---- scroll ----
    @Test fun alFondoExactoNoReancla() {
        assertFalse(BottomPin.needsPin(true, false, snap()))
        assertEquals(0, BottomPin.overflow(snap()))
    }

    @Test fun lineaPartidaPorViewportMasPequenoReancla() {
 // El viewport se achica (insets/teclado) y la última línea queda cortada a media altura.
        val s = snap(end = 730)
        assertEquals(30, BottomPin.overflow(s))
        assertTrue(BottomPin.needsPin(true, false, s))
    }

    @Test fun ultimoElementoFueraDeLaVistaReancla() {
        assertTrue(BottomPin.needsPin(true, false, snap(lastIdx = 47, end = 700)))
    }

    @Test fun siElUsuarioSubioNoSeFuerza() {
        assertFalse(BottomPin.needsPin(false, false, snap(end = 730)))
        assertFalse(BottomPin.needsPin(false, false, snap(lastIdx = 30)))
    }

    @Test fun nadaEnPantallaCompletaNiMientrasSeDesplaza() {
        assertFalse(BottomPin.needsPin(true, true, snap(end = 730)))
        assertFalse(BottomPin.needsPin(true, false, snap(end = 730, scrolling = true)))
        assertFalse(BottomPin.needsPin(true, false, snap(total = 0, lastIdx = -1, offset = 0, size = 0)))
    }

    @Test fun tolerancia1pxYHuecoSoloSiHayAlgoArriba() {
        assertFalse(BottomPin.needsPin(true, false, snap(end = 759)))
        assertTrue(BottomPin.needsPin(true, false, snap(end = 800, back = true)))
        assertFalse(BottomPin.needsPin(true, false, snap(end = 800, back = false))) // pocas líneas: hueco normal
    }

    @Test fun elReanclajeObservaElLayoutRealYHaySegundaPasada() {
        val ts = src("ui/terminal/TerminalScreen.kt")
        assertTrue(ts.contains("BottomPin.needsPin"))
        assertTrue(ts.contains("viewportEndOffset"))
        assertTrue(ts.contains("withFrameNanos"))
        assertTrue(ts.contains("repeat(2)"))
    }

 // ---- fluidez ----
    @Test fun panelesMasLargosYCurvasEnfaticas() {
        assertEquals(240, PanelFx.ENTER_MS)
        assertEquals(160, PanelFx.EXIT_MS)
        val app = src("ui/TerminalApp.kt")
        assertTrue(app.contains("PanelDecelerate") && app.contains("PanelAccelerate"))
        assertTrue(app.contains("CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)"))
    }

    @Test fun autocompletarYaNoEsEscalonadoYSeDibujaSinRecomponer() {
        val il = src("ui/terminal/InputLine.kt")
        assertFalse(il.contains("AcceptFadeTransformation"))
        assertFalse(il.contains("AcceptFx.steps"))
        assertTrue(il.contains("acceptVeil.value")) // leído en drawWithContent
        assertTrue(il.contains("getPathForRange"))
        assertFalse(src("core/HoldClear.kt").contains("val STEPS"))
    }

    @Test fun clearDuraAlgoMasYConCurvaSuave() {
        assertTrue(ClearFx.MS in 240..300)
        assertTrue(src("ui/terminal/TerminalScreen.kt").contains("ClearFx.EASING")) // curva enfática propia
    }

 // ---- temas ----
    private val nuevos = listOf(
        TerminalThemes.Crimson, TerminalThemes.Electric, TerminalThemes.Matrix,
        TerminalThemes.Ice, TerminalThemes.Blaze, TerminalThemes.Toxic, TerminalThemes.Silver,
    )

    @Test fun sieteTemasOledNuevosConContrasteAA() {
        assertEquals(7, nuevos.size)
        for (t in nuevos) {
            assertEquals(t.id, Color(0xFF000000), t.background)
            for ((name, c) in listOf("fg" to t.foreground, "prompt" to t.prompt, "cursor" to t.cursor,
                "error" to t.error, "dim" to t.dim, "suggestion" to t.suggestion)) {
                assertTrue("${t.id} $name", ThemeContrast.ratio(c, t.background) >= 4.5)
            }
            t.palette.forEachIndexed { i, c ->
                if (i != 0) assertTrue("${t.id} ansi$i", ThemeContrast.ratio(c, t.background) >= 4.5)
            }
            assertEquals(16, t.palette.size)
        }
    }

    @Test fun losTemasEstanEnSelectorSetYAjustes() {
        for (t in nuevos) {
            assertTrue(TerminalThemes.all.contains(t))
            assertTrue(TerminalThemes.contains(t.id))
            assertTrue(io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl.THEMES.contains(t.id))
            assertEquals(t, TerminalThemes.byId(t.id))
        }
        assertEquals(TerminalThemes.all.size, TerminalThemes.ids.toSet().size) // sin ids repetidos
        assertEquals(10, TerminalThemes.all.size) // 3 clásicos + 7 OLED
        val nombres = nuevos.map { it.displayName }
        assertEquals(nombres.toSet().size, nombres.size)
        assertTrue(src("commands/ThemeCommand.kt").contains("OLED"))
    }

 // ---- lines solo vía mutateLines ----
    private fun blockRanges(s: String, marker: String): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var from = 0
        while (true) {
            val i = s.indexOf(marker, from)
            if (i < 0) break
            val open = s.indexOf('{', i + marker.length - 1)
            var depth = 0
            var j = open
            while (j < s.length) {
                if (s[j] == '{') depth++ else if (s[j] == '}') { depth--; if (depth == 0) break }
                j++
            }
            out += open..j
            from = j
        }
        return out
    }

    @Test fun linesSoloSeMutaDentroDeMutateLinesODoClear() {
        val vm = src("ui/TerminalViewModel.kt")
        val allowed = blockRanges(vm, "mutateLines {") + blockRanges(vm, "private fun trim()") +
            blockRanges(vm, "doClear = {")
        val ops = Regex("""\blines\.(add|addAll|clear|removeAt|removeRange|remove|set|removeAll|retainAll)\(""")
        val bad = ops.findAll(vm).filter { m -> allowed.none { m.range.first in it } }
            .map { vm.substring(0, it.range.first).count { c -> c == '\n' } + 1 }.toList()
        assertTrue("lines mutada fuera de mutateLines/doClear en líneas $bad", bad.isEmpty())
 // trim() solo se llama dentro de mutateLines.
        val trims = Regex("""(?<![.\w])trim\(\)""").findAll(vm)
            .filter { !vm.substring(maxOf(0, it.range.first - 12), it.range.first).contains("fun ") }
        assertTrue(trims.all { m -> allowed.any { m.range.first in it } })
 // Fuera del ViewModel nadie toca vm.lines.
        val others = File("src/main/java/io/github/cyberdi3go/penguinshell").walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "TerminalViewModel.kt" }
            .filter { Regex("""vm\.lines\.(add|addAll|clear|remove)""").containsMatchIn(it.readText()) }
            .map { it.name }.toList()
        assertTrue("mutan vm.lines: $others", others.isEmpty())
    }

    @Test fun showListUsaLaEntradaPublicaDelViewModel() {
        val app = src("ui/TerminalApp.kt")
        assertTrue(app.contains("vm.appendCompletionList(rows)"))
        assertFalse(app.contains("listIds"))
        val vm = src("ui/TerminalViewModel.kt")
        val body = vm.substringAfter("fun appendCompletionList").substringBefore("followTick++")
        assertTrue(body.contains("append("))
    }
}
