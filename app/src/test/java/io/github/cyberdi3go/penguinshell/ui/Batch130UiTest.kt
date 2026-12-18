package io.github.cyberdi3go.penguinshell.ui

import androidx.compose.ui.graphics.Color
import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import io.github.cyberdi3go.penguinshell.core.CommandCompleter
import io.github.cyberdi3go.penguinshell.core.CompleteResult
import io.github.cyberdi3go.penguinshell.data.ConfigSchema
import io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl
import io.github.cyberdi3go.penguinshell.ui.ansi.AnsiParser
import io.github.cyberdi3go.penguinshell.ui.terminal.EditLine
import io.github.cyberdi3go.penguinshell.ui.terminal.ExtraKey
import io.github.cyberdi3go.penguinshell.ui.terminal.ExtraKeys
import io.github.cyberdi3go.penguinshell.ui.terminal.HistoryCursor
import io.github.cyberdi3go.penguinshell.ui.terminal.KeyAction
import io.github.cyberdi3go.penguinshell.ui.terminal.TerminalLayout
import io.github.cyberdi3go.penguinshell.ui.theme.ThemeContrast
import io.github.cyberdi3go.penguinshell.ui.theme.ThemePreview
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.3.0 (UI): temas nuevos, vista previa, teclas extra, Ctrl fijo, historial y medidas. */
class Batch130UiTest {

 // ------------------------------------------------------------ temas

    @Test fun registryMatchesEngineAndIsUnique() {
        assertEquals(SettingsStoreImpl.THEMES.toList(), TerminalThemes.ids)
        assertEquals(TerminalThemes.ids.size, TerminalThemes.ids.toSet().size)
        assertEquals(10, TerminalThemes.all.size) // 3 clásicos + 7 OLED
        for (t in TerminalThemes.all) {
            assertEquals(t.id, 16, t.palette.size)
            assertEquals(t, TerminalThemes.byId(t.id.uppercase()))
            assertEquals(t.id, SettingsStoreImpl.normalizeTheme(t.id))
        }
    }

    @Test fun everyThemeIsReadable() {
        for (t in TerminalThemes.all) {
            val fg = ThemeContrast.ratio(t.foreground, t.background)
            assertTrue("${t.id} foreground $fg < 4.5", fg >= 4.5)
            assertTrue("${t.id} prompt", ThemeContrast.ratio(t.prompt, t.background) >= 4.5)
            assertTrue("${t.id} error", ThemeContrast.ratio(t.error, t.background) >= 3.0)
            assertTrue("${t.id} suggestion", ThemeContrast.ratio(t.suggestion, t.background) >= 3.0)
        }
    }

    @Test fun contrastFormula() {
        assertEquals(21.0, ThemeContrast.ratio(Color.Black, Color.White), 0.01)
        assertEquals(1.0, ThemeContrast.ratio(Color.Red, Color.Red), 0.0001)
 // #F8F8F2 sobre #282A36 ≈ 13,4:1.
        assertEquals(13.36, ThemeContrast.ratio(Color(0xFFF8F8F2), Color(0xFF282A36)), 0.05)
    }

    @Test fun lightThemesAreLight() {
        val light = TerminalThemes.all.filter { ThemeContrast.luminance(it.background) > 0.5 }.map { it.id }.toSet()
        assertEquals(emptySet<String>(), light) // solo temas oscuros
    }

    @Test fun themePreviewShowsEveryThemeInItsColors() {
        val lines = ThemePreview.lines("electric")
        assertEquals(TerminalThemes.all.size + 1, lines.size)
        val plain = lines.map { AnsiParser.strip(it) }
        TerminalThemes.all.forEachIndexed { i, t -> assertTrue(plain[i], plain[i].contains(t.id)) }
        assertEquals(1, plain.count { it.startsWith("* ") })
        assertTrue(plain.first { it.startsWith("* ") }.contains("electric"))
        assertTrue(lines[0].contains("\u001B[48;2;0;0;0m")) // fondo del tema minimal
        assertTrue(lines.all { it == lines.last() || it.endsWith("\u001B[0m") })
        assertEquals(0, ThemePreview.lines("nope").count { AnsiParser.strip(it).startsWith("* ") })
    }

    @Test fun themeNamesAreCompleted() {
        val names = listOf("theme", "help")
        assertEquals(CompleteResult.Replace("theme electric "), CommandCompleter.complete("theme ele", names))
        assertEquals(CompleteResult.Replace("theme green-crt "), CommandCompleter.complete("theme gr", names))
        assertEquals(CompleteResult.Replace("theme carbon "), CommandCompleter.complete("theme ca", names))
        assertTrue(ConfigSchema.find("theme")!!.allowed.contains("toxic"))
    }

 // ------------------------------------------------------------ ajuste ctrl-hint (antes extra-keys)

    @Test fun ctrlHintSettingKeepsOldAlias() {
        val k = ConfigSchema.find("ctrl-hint")!!
        assertEquals(k, ConfigSchema.find("extra-keys"))
        assertTrue(ConfigSchema.KEYS.none { it.name == "extra-keys" })
        assertEquals("on", k.default())
        assertEquals("off", k.parse("OFF"))
        assertNull(k.parse("maybe"))
        assertFalse(k.set(TerminalSettings(), "off").extraKeys)
        assertTrue(TerminalSettings().extraKeys)
    }

 // ------------------------------------------------------------ teclas extra

    private val line = EditLine("open maps", 4)

    @Test fun arrowsMoveCursorWithinBounds() {
        assertEquals(KeyAction.Edit(EditLine("open maps", 3)), ExtraKeys.press(ExtraKey.LEFT, line))
        assertEquals(KeyAction.Edit(EditLine("open maps", 5)), ExtraKeys.press(ExtraKey.RIGHT, line))
        assertEquals(KeyAction.Edit(EditLine("ab", 0)), ExtraKeys.press(ExtraKey.LEFT, EditLine("ab", 0)))
        assertEquals(KeyAction.Edit(EditLine("ab", 2)), ExtraKeys.press(ExtraKey.RIGHT, EditLine("ab", 2)))
        assertEquals(KeyAction.HistoryPrev, ExtraKeys.press(ExtraKey.UP, line))
        assertEquals(KeyAction.HistoryNext, ExtraKeys.press(ExtraKey.DOWN, line))
    }

    @Test fun symbolKeysInsertAtCursor() {
        assertEquals(KeyAction.Edit(EditLine("open| maps", 5)), ExtraKeys.press(ExtraKey.PIPE, line))
        assertEquals(KeyAction.Edit(EditLine("a-", 2)), ExtraKeys.press(ExtraKey.DASH, EditLine("a", 1)))
        assertEquals(KeyAction.Edit(EditLine("/", 1)), ExtraKeys.press(ExtraKey.SLASH, EditLine("", 0)))
        assertEquals(KeyAction.Complete, ExtraKeys.press(ExtraKey.TAB, line))
        assertEquals(KeyAction.Escape, ExtraKeys.press(ExtraKey.ESC, line))
        assertEquals(KeyAction.ToggleCtrl, ExtraKeys.press(ExtraKey.CTRL, line))
    }

    @Test fun ctrlCombos() {
        assertEquals(KeyAction.Interrupt, ExtraKeys.ctrlCombo('c', line))
        assertEquals(KeyAction.ClearScreen, ExtraKeys.ctrlCombo('L', line))
        assertEquals(KeyAction.Edit(EditLine("open maps", 0)), ExtraKeys.ctrlCombo('a', line))
        assertEquals(KeyAction.Edit(EditLine("open maps", 9)), ExtraKeys.ctrlCombo('e', line))
        assertEquals(KeyAction.Edit(EditLine(" maps", 0)), ExtraKeys.ctrlCombo('u', line))
        assertEquals(KeyAction.Edit(EditLine("open", 4)), ExtraKeys.ctrlCombo('k', line))
        assertEquals(KeyAction.Edit(EditLine("open ", 5)), ExtraKeys.ctrlCombo('w', EditLine("open maps", 9)))
        assertEquals(KeyAction.Edit(EditLine("", 0)), ExtraKeys.ctrlCombo('w', EditLine("open   ", 7)))
        assertEquals(KeyAction.Search, ExtraKeys.ctrlCombo('r', line))
        assertNull(ExtraKeys.ctrlCombo('z', line))
        assertNull(ExtraKeys.ctrlCombo('1', line))
    }

    @Test fun typedCharDetectsSingleImeInsert() {
        assertEquals('c', ExtraKeys.typedChar(EditLine("ls", 2), "lsc"))
        assertEquals('x', ExtraKeys.typedChar(EditLine("ls", 1), "lxs"))
        assertNull(ExtraKeys.typedChar(EditLine("ls", 2), "l"))
        assertNull(ExtraKeys.typedChar(EditLine("ls", 2), "ls -la"))
        assertNull(ExtraKeys.typedChar(EditLine("ls", 0), "lsx")) // no está en el cursor
    }

 // ------------------------------------------------------------ historial

    @Test fun historyCursorBrowsesAndRestoresDraft() {
        val h = listOf("ls", "date", "theme nord")
        val c = HistoryCursor()
        assertNull(c.next(h))
        assertEquals("theme nord", c.prev(h, "dra"))
        assertEquals("date", c.prev(h, "theme nord"))
        assertEquals("ls", c.prev(h, "date"))
        assertEquals("ls", c.prev(h, "ls")) // se queda en la más antigua
        assertEquals("date", c.next(h))
        assertEquals("theme nord", c.next(h))
        assertEquals("dra", c.next(h)) // vuelve el borrador
        assertEquals(-1, c.index)
        assertNull(c.next(h))
        assertNull(HistoryCursor().prev(emptyList(), "x"))
        c.prev(h, "")
        c.reset()
        assertEquals(-1, c.index)
    }

 // ------------------------------------------------------------ medidas

    @Test fun layoutForPhoneTabletAndUltrawide() {
        assertEquals(4f, TerminalLayout.sideMarginDp(411f))
        assertEquals(12f, TerminalLayout.sideMarginDp(1000f))
        assertEquals(24f, TerminalLayout.sideMarginDp(1920f))
        assertEquals(1.4f, TerminalLayout.lineHeightFactor(15f))
        assertEquals(1.45f, TerminalLayout.lineHeightFactor(10f))
        assertEquals(1.3f, TerminalLayout.lineHeightFactor(28f))
        for (sp in 10..28) {
            val lh = sp * TerminalLayout.lineHeightFactor(sp.toFloat())
            assertTrue("line height $lh at $sp", lh >= sp * 1.25f && lh <= sp * 1.5f)
        }
    }
}
