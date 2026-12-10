/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptStyleTest {

    private fun contrastRatio(a: Color, b: Color): Float {
        val l1 = maxOf(a.luminance(), b.luminance())
        val l2 = minOf(a.luminance(), b.luminance())
        return (l1 + 0.05f) / (l2 + 0.05f)
    }

    @Test
    fun minimoDefaultPaintsUserAtHostInTerminalGreen() {
        val annotated = promptText("user@android:~$ ", TerminalThemes.Minimo, "default")
        assertEquals("user@android:~$ ", annotated.text)
        assertEquals(2, annotated.spanStyles.size)

        val userHostSpan = annotated.spanStyles[0]
        assertEquals(0, userHostSpan.start)
        assertEquals("user@android".length, userHostSpan.end)
        assertEquals(TERMINAL_GREEN, userHostSpan.item.color)

        val suffixSpan = annotated.spanStyles[1]
        assertEquals("user@android".length, suffixSpan.start)
        assertEquals(annotated.length, suffixSpan.end)
        assertEquals(TerminalThemes.Minimo.foreground, suffixSpan.item.color)
    }

    @Test
    fun everyThemeDifferentiatesUserAtHostFromCommandTextHarmoniouslyWhenDefault() {
        for (theme in TerminalThemes.all) {
            val accent = resolvePromptColor("default", theme)
            assertNotEquals("user@host debe diferenciarse del comando en ${theme.id}", theme.foreground, accent)
            val ratio = contrastRatio(accent, theme.background)
            assertTrue("Contraste insuficiente en ${theme.id}: $ratio", ratio >= 4.5f)

            val annotated = promptText("user@android:~$ ", theme, "default")
            assertEquals(accent, annotated.spanStyles[0].item.color)
 // usuario@equipo en un solo color; carpeta, « $ » y texto en el tono del tema.
            assertEquals(2, annotated.spanStyles.size)
            assertEquals("user@android", annotated.text.substring(annotated.spanStyles[0].start, annotated.spanStyles[0].end))
            assertEquals(theme.foreground, annotated.spanStyles[1].item.color)
            assertEquals("user@android:~$ ", annotated.text)
        }
 // Los OLED mantienen su color oficial de prompt; minimo mantiene verde terminal.
        assertEquals(TERMINAL_GREEN, resolvePromptColor("default", TerminalThemes.Minimo))
        assertEquals(TerminalThemes.Matrix.prompt, resolvePromptColor("default", TerminalThemes.Matrix))
        assertEquals(TerminalThemes.Electric.prompt, resolvePromptColor("default", TerminalThemes.Electric))
    }

    @Test
    fun explicitColorsApplyToUserAtHostInAnyTheme() {
        val colors = SettingsStoreImpl.PROMPT_COLORS.filter { it != "default" }
        assertEquals(7, colors.size)

        for (c in colors) {
            val darkColor = resolvePromptColor(c, TerminalThemes.Matrix)
            val annotated = promptText("user@android:~$ ", TerminalThemes.Matrix, c)
            assertEquals(darkColor, annotated.spanStyles[0].item.color)
            assertEquals(TerminalThemes.Matrix.foreground, annotated.spanStyles[1].item.color)

 // En tema claro nunca se pinta en blanco invisible sobre fondo claro.
            val lightColor = resolvePromptColor(c, LIGHT_THEME)
            assertNotEquals(LIGHT_THEME.background, lightColor)
            assertTrue(
                "AA contrast on minimal-light for $c",
                contrastRatio(lightColor, LIGHT_THEME.background) >= 4.5f,
            )
        }
    }

    @Test
    fun shortPromptUsesResolvedColor() {
        val annotated = promptText("~ › ", TerminalThemes.Minimo, "cyan")
        assertEquals(1, annotated.spanStyles.size)
        assertEquals(resolvePromptColor("cyan", TerminalThemes.Minimo), annotated.spanStyles[0].item.color)
    }

    @Test
    fun unknownColorFallsBackToDefault() {
        assertEquals(TERMINAL_GREEN, resolvePromptColor("invalid", TerminalThemes.Minimo))
        assertEquals(TerminalThemes.Electric.prompt, resolvePromptColor("invalid", TerminalThemes.Electric))
        assertTrue(SettingsStoreImpl.PROMPT_COLORS.contains("default"))
    }

    private val LIGHT_THEME = io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes.Minimo.copy(id = "test-light", displayName = "Test Light", background = androidx.compose.ui.graphics.Color(0xFFFAFAF7), foreground = androidx.compose.ui.graphics.Color(0xFF1F2328), prompt = androidx.compose.ui.graphics.Color(0xFF000000), cursor = androidx.compose.ui.graphics.Color(0xFF8A8F96), error = androidx.compose.ui.graphics.Color(0xFF000000), dim = androidx.compose.ui.graphics.Color(0xFF6B6F76))
}
