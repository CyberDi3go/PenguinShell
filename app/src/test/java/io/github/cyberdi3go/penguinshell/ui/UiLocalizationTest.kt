/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui

import io.github.cyberdi3go.penguinshell.ui.fastfetch.FastfetchFormatter
import io.github.cyberdi3go.penguinshell.ui.palette.PaletteCatalog
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiLocalizationTest {

    private val spanishChars = Regex("[áéíóúÁÉÍÓÚñÑ¿¡«»]")

    @Test
    fun themeIdsPreservedAndDisplayNamesInEnglish() {
        assertEquals(
            listOf(
                "carbon", "amber-crt", "green-crt",
                "crimson", "electric", "matrix", "ice", "blaze", "toxic", "silver",
            ),
            TerminalThemes.ids,
        )
        for (theme in TerminalThemes.all) {
            assertFalse(
                "Theme displayName must be English: ${theme.displayName}",
                spanishChars.containsMatchIn(theme.displayName),
            )
        }
        assertEquals("Carbon", TerminalThemes.Minimo.displayName)
        assertEquals("Amber CRT", TerminalThemes.Ambar.displayName)
        assertEquals("Green CRT", TerminalThemes.Phosphor.displayName)
    }

    @Test
    fun paletteEntriesAndGroupsAreEnglish() {
        val entries = PaletteCatalog.entries(favorites = listOf("termux"), copyLine = "echo hi")
        assertTrue(entries.isNotEmpty())
        assertEquals("line", PaletteCatalog.GROUP_LINE)
        assertEquals("favorites", PaletteCatalog.GROUP_FAV)
        assertEquals("terminal", PaletteCatalog.GROUP_UI)
        assertEquals("commands", PaletteCatalog.GROUP_CMD)
        for (e in entries) {
            assertFalse("Group in Spanish: ${e.group}", spanishChars.containsMatchIn(e.group))
            assertFalse("Description in Spanish: ${e.description}", spanishChars.containsMatchIn(e.description))
        }
    }

    @Test
    fun fastfetchUsesEnglishDecimalPoint() {
        assertEquals("1.5 GiB", FastfetchFormatter.formatBytes((1.5 * (1L shl 30)).toLong()))
        assertEquals("512.0 MiB", FastfetchFormatter.formatBytes(512L shl 20))
    }
}
