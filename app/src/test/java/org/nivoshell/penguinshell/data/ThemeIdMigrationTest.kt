package org.nivoshell.penguinshell.data

import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.commands.ThemeCommand
import org.nivoshell.penguinshell.core.CommandCompleter
import org.nivoshell.penguinshell.ui.theme.TerminalThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** 1.2.6 / ids antiguos solo como alias ocultos; renombrados → nuevo, retirados → por defecto. */
class ThemeIdMigrationTest {
    private val legacy = mapOf(
        "minimo" to "carbon", "minimal" to "carbon", "ambar" to "amber-crt", "amber" to "amber-crt", "phosphor" to "green-crt",
 // retirados → tema por defecto
        "minimo-claro" to "carbon", "minimal-light" to "carbon", "verde" to "carbon", "green" to "carbon", "dracula" to "carbon",
        "nord" to "carbon", "solarized-light" to "carbon", "dracula-oled" to "carbon", "catppuccin-mocha-oled" to "carbon",
 // los OLED caen en el monocromo más cercano
        "aurora-oled" to "ice", "ember-oled" to "blaze", "neon-tokyo-oled" to "electric", "deep-sea-oled" to "electric",
        "sakura-oled" to "crimson", "volt-oled" to "toxic", "red-alert" to "crimson", "nord-oled" to "ice",
        "gruvbox-oled" to "blaze", "night-city" to "electric",
    )

    @Test fun savedLegacyThemeIsMigrated() {
        for ((old, new) in legacy) {
            assertEquals(old, new, SettingsStoreImpl.sanitize(TerminalSettings(themeId = old)).themeId)
            assertEquals(old, new, SettingsStoreImpl.normalizeTheme(old.uppercase()))
            assertEquals(old, new, BackupValidator.sanitizeTheme(old, "toxic"))
            assertEquals(old, new, TerminalThemes.byId(old).id)
        }
        assertNull(SettingsStoreImpl.normalizeTheme("nope"))
 // Los temas nuevos no cambian.
        assertEquals("matrix", SettingsStoreImpl.normalizeTheme("matrix"))
    }

    @Test fun legacyIdsNeverShown() {
        val shown = SettingsStoreImpl.THEMES + TerminalThemes.ids +
            CommandCompleter.subcommands("theme", emptyList()) + ConfigSchema.KEYS.first { it.name == "theme" }.allowed
        val tokens = shown.flatMap { it.lowercase().split(Regex("[^a-z-]+")) }.toSet()
        for (old in legacy.keys) assertFalse(old, old in tokens)
        assertFalse(ThemeCommand().manual.contains("dracula"))
        assertEquals("carbon", TerminalSettings().themeId)
        assertEquals("carbon", TerminalThemes.DEFAULT_ID)
        assertEquals(41, TerminalThemes.all.size)
        assertEquals(41, TerminalThemes.ids.distinct().size)
        for (t in TerminalThemes.editions + TerminalThemes.slots + TerminalThemes.collections) {
            assertEquals(t.prompt, t.palette[14])
            assertEquals(t.promptFail, t.palette[9])
            for (color in listOf(t.prompt, t.foreground, t.error, t.cursor))
                org.junit.Assert.assertTrue(t.id, org.nivoshell.penguinshell.ui.theme.ThemeContrast.ratio(color, t.background) >= 4.5)
            org.junit.Assert.assertTrue(t.id, org.nivoshell.penguinshell.ui.theme.ThemeContrast.ratio(t.suggestion, t.background) >= 3)
        }
    }
}
