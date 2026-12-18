/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import androidx.compose.ui.graphics.Color
import org.nivoshell.penguinshell.data.SettingsStoreImpl
import org.nivoshell.penguinshell.ui.terminal.PROMPT_GLOW_ALPHA
import org.nivoshell.penguinshell.ui.terminal.promptText
import org.nivoshell.penguinshell.ui.theme.TerminalTheme
import org.nivoshell.penguinshell.ui.theme.TerminalThemes
import org.nivoshell.penguinshell.ui.theme.ThemeContrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** temas OLED monocromáticos intensos (Crimson, Electric, Matrix, Ice, Blaze, Toxic, Silver). */
class R42CoreTest {
    private val ids = listOf("crimson", "electric", "matrix", "ice", "blaze", "toxic", "silver")
    private val themes: List<TerminalTheme> = ids.map { TerminalThemes.byId(it) }

 /** Matiz 0..360 y saturación HSV 0..1. */
    private fun hs(c: Color): Pair<Double, Double> {
        val r = c.red.toDouble(); val g = c.green.toDouble(); val b = c.blue.toDouble()
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val d = mx - mn
        val h = when {
            d == 0.0 -> 0.0
            mx == r -> 60 * (((g - b) / d) % 6)
            mx == g -> 60 * ((b - r) / d + 2)
            else -> 60 * ((r - g) / d + 4)
        }
        return ((h + 360) % 360) to (if (mx == 0.0) 0.0 else d / mx)
    }

    private fun hueDiff(a: Double, b: Double): Double { val d = abs(a - b) % 360; return min(d, 360 - d) }
    private fun dist(a: Color, b: Color): Double {
        val dr = (a.red - b.red).toDouble(); val dg = (a.green - b.green).toDouble(); val db = (a.blue - b.blue).toDouble()
        return Math.sqrt(dr * dr + dg * dg + db * db)
    }

    @Test fun sieteTemasConNombreCortoYOrdenEnElSelector() {
        val studio = listOf("lagoon", "iris", "dune", "cobalt", "moss", "rosewood", "moon", "synth",
            "p7-crt", "radar-crt", "studio-1", "studio-2", "studio-3") +
            listOf("fjord", "frost", "kelp", "opal", "abyss", "reef", "orchid", "sunset", "cherry", "flare", "lemon", "terrace", "pencil", "typer", "sepia", "slate", "vinyl", "indigo")
        assertEquals(listOf("carbon", "amber-crt", "green-crt") + ids + studio, TerminalThemes.ids)
        assertEquals((ids + studio).toSet(), SettingsStoreImpl.THEMES - setOf("carbon", "amber-crt", "green-crt"))
        for (t in themes) assertTrue(t.id, t.displayName.length <= 8)
    }

    @Test fun fondoNegroPuroYContrasteAAEnTodoElTema() {
        for (t in themes) {
            assertEquals(t.id, Color(0xFF000000), t.background)
            for ((n, c) in listOf("fg" to t.foreground, "prompt" to t.prompt, "cursor" to t.cursor, "error" to t.error,
                "dim" to t.dim, "suggestion" to t.suggestion, "fail" to t.promptFail)) {
                assertTrue("${t.id} $n", ThemeContrast.ratio(c, t.background) >= 4.5)
            }
            assertEquals(16, t.palette.size)
            for (i in 1..15) assertTrue("${t.id} ansi$i", ThemeContrast.ratio(t.palette[i], t.background) >= 4.5)
        }
    }

    @Test fun ningunTemaTieneRosaMagentaNiMorado() {
        for (t in themes) {
            val all = listOf(t.foreground, t.prompt, t.cursor, t.error, t.dim, t.suggestion, t.promptFail, t.selection) + t.palette
            for (c in all) {
                val (h, s) = hs(c)
                val lum = ThemeContrast.luminance(c)
 // Magenta / morado saturado (sigue vetado).
                assertTrue("${t.id} ${hex(c)}: matiz $h", s < 0.12 || h < 255 || h > 345)
 // rosa pálido — matiz 290–360° o 0–15°, poca saturación y mucha luminosidad.
 // El blanco (s ≈ 0) y el rojo vivo saturado (s > 0,55) no cuentan.
                val rosaHue = h >= 290.0 || h <= 15.0
                val rosaPalido = rosaHue && s in 0.08..0.55 && lum >= 0.35
                assertTrue("${t.id} ${hex(c)}: rosa pálido h=$h s=$s L=$lum", !rosaPalido)
            }
        }
    }

    private fun hex(c: Color): String =
        "#%02X%02X%02X".format((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())

    @Test fun monocromoUsuarioEquipoEnUnColorYElRestoEnOtroTonoDelMismo() {
        for (t in themes) {
 // Plata: el acento es blanco puro (sin matiz); el resto de tonos van en su plata azulada.
            val ref = if (hs(t.prompt).second > 0.08) t.prompt else t.foreground
            val (hp, _) = hs(ref)
 // Texto (y con él carpeta y `$`), cursor, tenue y selección en el mismo matiz que el acento.
            for ((n, c) in listOf("fg" to t.foreground, "cursor" to t.cursor, "dim" to t.dim, "suggestion" to t.suggestion, "sel" to t.selection)) {
                val (h, s) = hs(c)
                if (s > 0.08) assertTrue("${t.id} $n matiz", hueDiff(h, hp) <= 25)
            }
 // Otro tono: el texto no es el color del acento y el tenue es más oscuro que el texto.
            assertNotEquals(t.id, t.prompt, t.foreground)
            assertTrue("${t.id} tenue más oscuro", ThemeContrast.luminance(t.dim) < ThemeContrast.luminance(t.foreground))
            assertTrue("${t.id} el acento destaca", dist(t.prompt, t.foreground) > 0.1)
 // El acento es el color más saturado/brillante del tema (plata: el blanco puro).
            assertTrue("${t.id} acento brillante", ThemeContrast.ratio(t.prompt, t.background) >= 5.0)
        }
    }

    @Test fun elPromptPintaUsuarioEquipoEnUnSoloColorConHaloVisible() {
        assertTrue(PROMPT_GLOW_ALPHA >= 0.5f)
        for (t in themes) {
            assertTrue(t.promptGlow)
            val a = promptText("user@android:~$ ", t, "default")
            assertEquals(2, a.spanStyles.size)
            val id = a.spanStyles[0]
            assertEquals("user@android", a.text.substring(id.start, id.end))
            assertEquals(t.prompt, id.item.color)
            assertNotNull(id.item.shadow)
            assertEquals(t.prompt.copy(alpha = PROMPT_GLOW_ALPHA), id.item.shadow!!.color)
            assertEquals(t.foreground, a.spanStyles[1].item.color) // carpeta, `$` y texto
        }
    }

    @Test fun ansiLegibleLsGitYErroresSeDistinguen() {
        for (t in themes) {
 // rojo, verde, amarillo, azul y cian (ls, git status, avisos) se distinguen entre sí, normales y brillantes.
            for (base in listOf(0, 8)) {
                val slots = listOf(1, 2, 3, 4, 6).map { t.palette[base + it] }
                for (i in slots.indices) for (j in i + 1 until slots.size) {
 // azul y cian brillantes son vecinos por naturaleza: basta con que no sean idénticos.
                    val min = if (i == 3 && j == 4) 0.12 else 0.25
                    assertTrue("${t.id} ansi ${base + 1}..: ${slots[i].value} vs ${slots[j].value}", dist(slots[i], slots[j]) > min)
                }
            }
 // El magenta (5/13) es neutro o del propio tono: nunca otro color.
            for (i in listOf(5, 13)) {
                val (h, s) = hs(t.palette[i])
                assertTrue("${t.id} magenta $i", s < 0.5 || hueDiff(h, hs(t.prompt).first) <= 25)
            }
 // Los errores se distinguen del texto y del acento.
            assertTrue("${t.id} error vs texto", dist(t.error, t.foreground) > 0.3)
            assertTrue("${t.id} error vs acento", dist(t.error, t.prompt) > 0.3)
            assertTrue("${t.id} \$ fallido vs texto", dist(t.promptFail, t.foreground) > 0.3)
            assertTrue("${t.id} \$ fallido vs acento", dist(t.promptFail, t.prompt) > 0.3)
        }
    }

    @Test fun elTemaRojoMarcaElErrorConOtraSenal() {
        val t = TerminalThemes.Crimson
        for (c in listOf(t.error, t.promptFail)) {
            val (h, _) = hs(c)
            assertTrue("amarillo/ámbar: $h", h in 35.0..70.0)
        }
 // En los demás, el `$` fallido sigue siendo un rojo suave.
        for (o in themes - t) {
            val (h, s) = hs(o.promptFail)
            assertTrue("${o.id}: rojo", (h < 15 || h > 345) && s > 0.4)
        }
    }

    @Test fun elPs1DeLasPestanasUsaElColorExactoDelAcentoDelTema() {
        for (t in themes) {
            val sgr = t.tabAccent
            val idx = if (sgr in 30..37) sgr - 30 else sgr - 90 + 8
            assertEquals("${t.id}: SGR $sgr", t.prompt, t.palette[idx])
            val failIdx = if (t.tabFail in 30..37) t.tabFail - 30 else t.tabFail - 90 + 8
            assertTrue("${t.id}: fallo legible", ThemeContrast.ratio(t.palette[failIdx], t.background) >= 4.5)
            val ps = PromptFormat.tabPromptCommand("pixel", sgr, t.tabFail)
            assertTrue(ps.contains("[1;${sgr}m"))
            assertTrue(ps.contains("__tl_s=${t.tabFail}"))
        }
 // Códigos fuera de rango no inyectan nada.
        val bad = PromptFormat.tabPromptCommand("pixel", 999, -1)
        assertTrue(bad.contains("[1;92m") && bad.contains("__tl_s=91"))
    }

    @Test fun losOledAntiguosCaenEnElMonocromoMasCercano() {
        val m = mapOf(
            "aurora-oled" to "ice", "ember-oled" to "blaze", "neon-tokyo-oled" to "electric", "deep-sea-oled" to "electric",
            "sakura-oled" to "crimson", "volt-oled" to "toxic", "red-alert" to "crimson", "nord-oled" to "ice",
            "gruvbox-oled" to "blaze", "night-city" to "electric",
            "dracula-oled" to "carbon", "catppuccin-mocha-oled" to "carbon",
        )
        for ((old, new) in m) {
            assertEquals(old, new, TerminalThemes.byId(old).id)
            assertEquals(old, new, SettingsStoreImpl.normalizeTheme(old))
            assertTrue(old, old !in TerminalThemes.ids)
        }
    }

    @Test fun losClasicosNoSeTocan() {
        assertEquals(Color(0xFFD4D4D4), TerminalThemes.Minimo.foreground)
        assertEquals(Color(0xFFF5F5F5), TerminalThemes.Minimo.prompt)
        assertEquals(Color(0xFFFFB000), TerminalThemes.Ambar.foreground)
        assertEquals(Color(0xFF33FF33), TerminalThemes.Phosphor.foreground)
        for (t in listOf(TerminalThemes.Minimo, TerminalThemes.Ambar, TerminalThemes.Phosphor)) {
            assertEquals(false, t.promptGlow)
            assertEquals(92, t.tabAccent)
        }
    }

    @Test fun listadoYAyudaNombranLosTemasNuevos() {
        val manual = org.nivoshell.penguinshell.commands.ThemeCommand().manual
        for (id in ids) assertTrue(id, manual.contains(id))
        assertTrue(!manual.contains("aurora") && !manual.contains("sakura"))
        val plain = org.nivoshell.penguinshell.ui.theme.ThemePreview.lines("matrix")
            .map { org.nivoshell.penguinshell.ui.ansi.AnsiParser.strip(it) }
        for (id in ids) assertTrue(id, plain.any { it.contains(id) })
        assertTrue(plain.first { it.startsWith("* ") }.contains("matrix"))
    }
}
