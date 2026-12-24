// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.core.AppMatcher.App

class AppLettersTest {
    private val apps = listOf("Zoom", "Álbum", "1Password", "agenda", "Ñandú", "🐧").mapIndexed { i, s -> App(s, "p$i") }

    @Test fun accentsShareTheirLetterAndTheRestGoesLast() {
        val letters = AppLetters(apps)
        assertEquals(listOf('A', 'N', 'Z', '#'), letters.all)
        assertEquals(setOf("p1", "p3"), letters['A'])
        assertEquals(setOf("p2", "p5"), letters['#'])
        assertEquals(letters.all, AppLetters.sorted(apps).map(AppLetters::of).distinct())
    }

    @Test fun theMatchIsMarkedOnTheNameThatIsShown() {
        assertEquals(0..1, matchIn(App("Álbum", "p"), "al"))
        assertEquals(8..10, matchIn(App("Gestión red local", "p"), "red"))
        assertEquals(null, matchIn(App("Notas", "p"), "red"))
        assertEquals(null, matchIn(App("Notas", "p"), "  "))
    }

    @Test fun everyPointOfTheStripHasALetter() {
        assertEquals(0, AppLetters.at(-40f, 100f, 4))
        assertEquals(1, AppLetters.at(25f, 100f, 4))
        assertEquals(3, AppLetters.at(100f, 100f, 4))
        assertEquals(-1, AppLetters.at(5f, 0f, 4))
        assertEquals(-1, AppLetters.at(5f, 100f, 0))
    }
}
