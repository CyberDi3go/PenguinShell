/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui

import org.nivoshell.penguinshell.ui.fastfetch.FastfetchFormatter
import org.nivoshell.penguinshell.ui.palette.PaletteCatalog
import org.nivoshell.penguinshell.ui.theme.TerminalThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiLocalizationTest {

    private val englishWords = Regex("\\b(the|and|with|your|shows?|opens?|clears?)\\b", RegexOption.IGNORE_CASE)

    @Test
    fun legacyThemeNamesPreservedAndStudioLocalized() {
        assertEquals(
            listOf(
                "carbon", "amber-crt", "green-crt",
                "crimson", "electric", "matrix", "ice", "blaze", "toxic", "silver",
            ),
            TerminalThemes.ids.take(10),
        )
        assertEquals(listOf("Laguna", "Iris", "Duna", "Cobalto", "Bosque", "Cerezo", "Lunar",
            "Sintetizador", "Fósforo P7", "Radar"), TerminalThemes.editions.map { it.displayName })
        assertEquals(listOf("Personal 1", "Personal 2", "Personal 3"), TerminalThemes.slots.map { it.displayName })
        assertEquals("Carbon", TerminalThemes.Minimo.displayName)
        assertEquals("Ámbar CRT", TerminalThemes.Ambar.displayName)
        assertEquals("Verde CRT", TerminalThemes.Phosphor.displayName)
    }

    @Test
    fun paletteEntriesAndGroupsAreSpanish() {
        val entries = PaletteCatalog.entries(favorites = listOf("termux"), copyLine = "echo hi")
        assertTrue(entries.isNotEmpty())
        assertEquals("línea", PaletteCatalog.GROUP_LINE)
        assertEquals("favoritas", PaletteCatalog.GROUP_FAV)
        assertEquals("terminal", PaletteCatalog.GROUP_UI)
        assertEquals("órdenes", PaletteCatalog.GROUP_CMD)
        for (e in entries) {
            assertFalse("Descripción en inglés: ${e.description}", englishWords.containsMatchIn(e.description))
        }
    }

    @Test
    fun fastfetchUsesEnglishDecimalPoint() {
        assertEquals("1.5 GiB", FastfetchFormatter.formatBytes((1.5 * (1L shl 30)).toLong()))
        assertEquals("512.0 MiB", FastfetchFormatter.formatBytes(512L shl 20))
    }
}
