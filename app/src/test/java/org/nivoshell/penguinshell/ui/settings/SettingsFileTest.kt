// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.data.ConfigParser

class SettingsFileTest {
    private val look = StudioStyle.factory + mapOf("accent" to "Lime", "mobile-background" to "12",
        "crt-on" to "carbon", "pinned-themes" to "matrix", "studio-1.title" to "Mi tema", "studio-1.bg" to "0a0b0c")
    private val settings = TerminalSettings(user = "ana", host = "movil", favorites = listOf("org.example.notes"),
        mobileSwipeRight = "terminal", mobileTintIcons = true, fontSizeSp = 17.5f)

    private fun parse(text: String) = SettingsFile.parse(text.toByteArray())
    private fun ok(text: String) = parse(text) as SettingsFile.Result.Ok

    @Test fun aCompleteFileSurvivesTheRoundTrip() {
        val profiles = listOf(
            LauncherProfile.of("Trabajo", settings, look),
            LauncherProfile.of("Guardia 24.7", TerminalSettings(), StudioStyle.factory)
        )
        val text = SettingsFile.render(SettingsBundle(
            ConfigParser.render(settings, mapOf("ll" to "ls -la"), mapOf("ocio" to listOf("org.example.game"))),
            look, listOf("org.example.bank"), profiles
        ))
        for (variant in listOf(text, text.replace("\n", "\r\n"), "\uFEFF" + text)) {
            val file = ok(variant)
            assertEquals(settings, file.config.applyTo(TerminalSettings()))
            assertEquals(mapOf("ll" to "ls -la"), file.config.aliases)
            assertEquals(mapOf("ocio" to listOf("org.example.game")), file.config.tags)
            assertEquals(look, file.bundle.style)
            assertEquals(listOf("org.example.bank"), file.bundle.hidden)
            assertEquals(profiles.map { it.name }, file.bundle.profiles?.map { it.name })
            assertEquals(settings, file.bundle.profiles!![0].settings(settings))
            assertEquals(profiles.map { it.style }, file.bundle.profiles?.map { it.style })
        }
    }

    @Test fun anythingUnexpectedRejectsTheWholeFile() {
        val valid = SettingsFile.render(SettingsBundle(ConfigParser.render(settings), look))
        for (bad in listOf(
            "", "hola", "{}", valid.removePrefix("#"), valid.replace("settings 1", "settings 2"),
            valid.replace("[config]", "[otro]"), valid.replace("[style]", "[config]"),
            valid.replace("[config]\n", ""), valid.replace("icon-size = 80", "icon-size = 900"),
            "$valid\n[profile ../x]\nwrap = on", "$valid\n[profile ]\nwrap = on", "$valid\n[profile A]\nalias.x = open y",
            "$valid\n[profile A]\nwrap = on\n[profile A]\nwrap = off", "$valid\n[config]\n",
            valid + (1..9).joinToString("") { "\n[profile P$it]\nwrap = on" },
            valid + "\n[hidden]\n" + "app = org.example.a\n".repeat(40_000)
        )) assertTrue(bad.take(300), parse(bad) is SettingsFile.Result.Fail)
        assertTrue(SettingsFile.parse(byteArrayOf(-1, -2, 0, 5)) is SettingsFile.Result.Fail)
    }

    @Test fun importedAliasesFollowTheSameRulesAsTheTerminal() {
        val text = SettingsFile.render(SettingsBundle("alias.home = open x"))
        assertTrue(parse(text) is SettingsFile.Result.Fail)
        val builtin = SettingsFile.parse(SettingsFile.render(SettingsBundle("alias.apps = open x")).toByteArray(), { it == "apps" })
        assertTrue(builtin is SettingsFile.Result.Fail)
        val loop = SettingsFile.parse(SettingsFile.render(SettingsBundle("alias.a = b")).toByteArray(), aliases = mapOf("b" to "a"))
        assertTrue(loop is SettingsFile.Result.Fail)
    }

    @Test fun styleIgnoresValuesThatTheScreensDoNotOffer() {
        assertEquals(StudioStyle.factory, StudioStyle.clean(StudioStyle.factory))
        for ((key, value) in listOf(
            "accent" to "Negro", "glass" to "9", "background-shade" to "0", "mobile-background" to "-1",
            "mobile-background" to "7", "monitor" to "yes", "studio-1.bg" to "red", "studio-4.bg" to "000000",
            "studio-1.title" to "a\u0000b", "photo" to "/sdcard/x.jpg", "accent-hue" to "360"
        )) assertNull(key, StudioStyle.check(key, value))
        assertEquals("matrix,ice", StudioStyle.check("pinned-themes", "matrix, nada ,ice,matrix"))
        assertEquals("", StudioStyle.check("crt-on", ""))
    }

    @Test fun profilesKeepTheTerminalIdentityAndDetectChanges() {
        val profile = LauncherProfile.of("Trabajo", settings, look)
        assertTrue(profile.matches(settings, look))
        // Shared data can change without marking the profile as modified.
        assertTrue(profile.matches(settings, look + ("pinned-themes" to "") + ("studio-1.title" to "Otro")))
        assertTrue(profile.matches(settings.copy(user = "eva", host = "tablet"), look))
        assertFalse(profile.matches(settings.copy(mobileGravity = true), look))
        assertFalse(profile.matches(settings.copy(favorites = emptyList()), look))
        assertFalse(profile.matches(settings, look + ("glass" to "0")))
        val other = TerminalSettings(user = "eva", host = "tablet", favorites = listOf("org.example.mail"))
        assertEquals(settings.copy(user = "eva", host = "tablet"), profile.settings(other))
        // A profile without favorites clears the ones from the previous profile.
        val empty = LauncherProfile.of("Vacío", TerminalSettings(), look)
        assertEquals(emptyList<String>(), empty.settings(settings)!!.favorites)
        assertNull(LauncherProfile("Roto", "nada = 1", look).settings(settings))
    }

    @Test fun namesAreShortAndCannotBreakTheFile() {
        assertEquals("Guardia de noche", LauncherProfile.cleanName("  Guardia   de noche "))
        assertEquals("a b", LauncherProfile.cleanName("a\nb"))
        for (bad in listOf("", "  ", "a]", "[x", "-x", "a=b", "x".repeat(25))) assertNull(bad, LauncherProfile.cleanName(bad))
    }

    @Test fun theSummaryCountsOnlyWhatWouldChange() {
        val file = ok(SettingsFile.render(SettingsBundle(ConfigParser.render(settings, mapOf("ll" to "ls -la", "g" to "git status")),
            look, listOf("org.example.bank", "org.example.mail"), emptyList())))
        val same = SettingsFile.summary(file, settings, look, file.config.aliases,
            setOf("org.example.bank", "org.example.mail"), emptyList())
        assertTrue(same.isEmpty)
        val changed = SettingsFile.summary(file, settings.copy(mobileGravity = true, wrap = false), look + ("glass" to "0"),
            mapOf("ll" to "ls"), setOf("org.example.mail"), emptyList())
        assertEquals(2, changed.options)
        assertEquals(1, changed.look)
        assertEquals(setOf("ll", "g"), changed.aliases.keys)
        assertEquals(1, changed.hidden)
        assertFalse(changed.isEmpty)
    }

    @Test fun landingRowsDescribeTheCurrentChoices() {
        fun line(page: StudioPage, s: TerminalSettings = settings) = StudioSummary.of(page, s, "Laguna", "Lima", "Trabajo")
        assertEquals("Iconos en modo Flotar", line(StudioPage.Mobile))
        assertEquals("1 favorita, por nombre", line(StudioPage.Apps))
        assertEquals("Letra de 17,5 sp, prompt largo", line(StudioPage.Type))
        assertEquals("Letra de 15 sp, prompt corto", line(StudioPage.Type, TerminalSettings(promptStyle = "corto")))
        assertEquals("Acento Lima, tema Laguna", line(StudioPage.Look))
        assertEquals("Sin animaciones", line(StudioPage.General, TerminalSettings(anim = false)))
        assertEquals("Usas Trabajo", line(StudioPage.Profiles))
    }

    /** The app's own list of profiles survives an option that this version does not have. */
    @Test fun savedProfilesSurviveAnUnknownOption() {
        val text = SettingsFile.render(SettingsBundle("", profiles = listOf(
            LauncherProfile.of("Trabajo", settings, look), LauncherProfile.of("Casa", TerminalSettings(), StudioStyle.factory)
        ))).replace("[profile Casa]\n", "[profile Casa]\nfuture-option = on\n")
        assertTrue(parse(text) is SettingsFile.Result.Fail)
        val profiles = (SettingsFile.parse(text.toByteArray(), stored = true) as SettingsFile.Result.Ok).bundle.profiles!!
        assertEquals(listOf("Trabajo", "Casa"), profiles.map { it.name })
        assertEquals(settings, profiles[0].settings(settings))
        assertNotNull(profiles[1].settings(settings))
    }
}
