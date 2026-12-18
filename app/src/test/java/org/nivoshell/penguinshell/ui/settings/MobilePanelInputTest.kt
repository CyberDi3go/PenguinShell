// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.core.AppMatcher.App

class MobilePanelInputTest {
    @Test fun editorPreservesShortQueriesAndStripsControlCharactersBeforeCapping() {
        val query = "  Álbum 2 – 苹 "
        assertSame(query, mobileSearchText(query))
        assertEquals("Correo", mobileSearchText("\u0000Co\rrre\to\n"))
        assertEquals("a".repeat(100), mobileSearchText("\n".repeat(120) + "a".repeat(20_000)))
    }

    @Test fun pasteNeverTruncatesInsideASupplementaryCharacter() {
        val lens = "\uD83D\uDD0E"
        val prefix = "A".repeat(98)
        assertEquals(prefix + lens, mobileSearchText(prefix + lens + "X"))
        assertEquals(prefix + "B", mobileSearchText(prefix + "B" + lens + "X"))
        assertEquals("ab", mobileSearchText("\uDD0Eab\uD83D"))
    }

    private val personal = App("Correo", "app.mail")
    private val work = App("Correo", "app.mail@12")
    private val rows = listOf(personal, work)

    @Test fun emptyQueryRequiresExplicitSelectionAndNeverSkipsTheFirstRow() {
        assertNull(quickTarget(" ", rows, null))
        assertNull(quickTarget("correo", emptyList(), null))
        assertEquals(personal, quickTarget("correo", rows, null))
        assertEquals(personal, quickTarget("", rows, SearchChoice.move("", rows, null, down = true)))
        assertEquals(work, quickTarget("", rows, SearchChoice.move("", rows, null, down = false)))
    }

    @Test fun refreshingTheCatalogCannotSilentlySwitchTheChosenProfile() {
        val choice = SearchChoice("correo", work.packageName)
        assertEquals(work, quickTarget("correo", rows.reversed(), choice))
        assertNull(quickTarget("correo", listOf(personal), choice))
        assertNull(quickTarget("otro", rows, choice))
    }
}
