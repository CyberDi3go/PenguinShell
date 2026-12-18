// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.core.AppMatcher.App
import org.nivoshell.penguinshell.ui.desktop.DesktopCommand

class WorkCatalogTest {
    private val a = App("Writer móvil", "example.writer")
    private val b = App("Writer local", "example.local")
    private val index = VisibleAppIndex(listOf(a,b))

    @Test fun onlyExactPanelCommands() {
        assertEquals(WorkPage.Apps, WorkPage.parse("panel"))
        assertEquals(WorkPage.Files, WorkPage.parse("panel archivos"))
        assertEquals(WorkPage.Files, WorkPage.entries[4])
        assertEquals(WorkPage.Verify, WorkPage.parse("panel verificar"))
        assertNull(WorkPage.parse("panel verificar /tmp/example"))
        assertNull(WorkPage.parse("panel archivos; ls"))
        for (page in WorkPage.entries) assertEquals(page, WorkPage.parse("panel " + page.command))
        assertEquals(WorkPage.Tools, WorkPage.parse("panel cálculo"))
        for (text in listOf("panel; id", "panel extra", "panel notas | cat", "panel\nxfce", "panel \u0000", "panel  apps"))
            assertNull(WorkPage.parse(text))
    }

    @Test fun directVerifierDoesNotReplaceAnyKeyboardShortcutOrLosePrivacy() {
        assertEquals(listOf(WorkPage.Apps, WorkPage.Notes, WorkPage.Tools, WorkPage.Output, WorkPage.Files),
            WorkPage.shortcuts)
        assertTrue(WorkPage.Files.privateContent)
        assertTrue(WorkPage.Verify.privateContent)
        assertTrue(WorkPage.Notes.privateContent)
        assertTrue(WorkPage.Output.privateContent)
    }

    @Test fun allowListedDesktopOnly() {
        assertEquals(16, WorkLinux.entries.map { it.target }.toSet().size)
        for (item in WorkLinux.entries) {
            assertEquals(item.verb, DesktopCommand.parse("xfce " + item.verb))
            assertTrue(item.target.matches(Regex("[a-z]+")))
        }
        assertEquals(listOf(WorkLinux.Writer), WorkLinux.find("libre wr"))
        assertEquals(listOf(WorkLinux.Calc), WorkLinux.find("hoja calcul"))
        assertEquals(WorkLinux.entries, WorkLinux.find("xfce"))
        assertEquals(listOf(WorkLinux.Search), WorkLinux.find("buscar aplicaciones"))
        assertTrue(WorkLinux.find("buscar archivos").isEmpty())
        assertTrue(WorkLinux.find("xfce;").isEmpty())
    }

    @Test fun desktopSelectionCannotBecomeAnAndroidLaunch() {
        val old = WorkResults.build("writ", index, listOf(b.packageName), true)
        assertEquals(listOf(b.packageName,"linux/writer",a.packageName), old.ids)
        val first = WorkPick.move("writ", old.ids, null, true)
        val second = WorkPick.move("writ", old.ids, first, true)
        val changed = WorkResults.build("writ", index, emptyList(), true)
        assertEquals(b.packageName, changed.chosen(first))
        assertEquals("linux/writer", changed.chosen(second))
        assertNull(WorkResults.build("writ", index, emptyList(), false).chosen(second))
        assertNull(WorkResults.build("writer", index, emptyList(), true).chosen(second))
        assertNull(WorkPick.move("xyz", emptyList(), first, true))
    }

    @Test fun compactStripDoesNotBreakPhoneNavigation() {
        val old = WorkResults.build("", index, listOf(b.packageName), true)
        assertEquals(listOf(b.packageName,a.packageName), old.ids)
        assertEquals(a.packageName, old.chosen(WorkPick.move("",old.ids,null,false)))
        assertTrue(WorkResults.build("xfce", index, emptyList(), false).ids.isEmpty())
    }
    @Test fun shellPathsAreSingleArgumentsEvenWithSpacesAndApostrophes() {
        val folder = org.nivoshell.penguinshell.api.HomeEntry("Mis cosas", true, 0, 0, 1)
        val file = folder.copy(name = "it's a file; hola.txt", folder = false)
        assertEquals("~/'Mis cosas/it'\\''s a file; hola.txt'", homeArgument(listOf(folder), file))
    }
}
