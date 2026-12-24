// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.core

import org.junit.Assert.*
import org.junit.Test

class HomeGroupsTest {
    @Test fun acceptsOnlyGroupNames() {
        assertEquals("", HomeGroups.parse(" none "))
        assertEquals("red,casa", HomeGroups.parse("Red, casa,red"))
        assertNull(HomeGroups.parse("red,../x"))
        assertNull(HomeGroups.parse((0..HomeGroups.MAX).joinToString(",") { "g$it" }))
        assertEquals(emptyList<String>(), HomeGroups.names("a b"))
    }

    @Test fun titlesBecomeNamesForTheTerminal() {
        assertEquals("mi-trabajo", HomeGroups.slug("  Mi  Trabajo! "))
        assertEquals("musica", HomeGroups.slug("Música"))
        assertNull(HomeGroups.slug("¡!"))
        assertEquals("Mi trabajo", HomeGroups.title("mi-trabajo"))
        assertNotNull(HomeGroups.slug("Un nombre larguísimo de veras y más"))
    }

    @Test fun addingStopsAtTheLimitAndNeverRepeats() {
        var stored = ""
        repeat(HomeGroups.MAX + 3) { stored = HomeGroups.add(stored, "g$it") }
        assertEquals(HomeGroups.MAX, HomeGroups.names(stored).size)
        assertEquals(stored, HomeGroups.add(stored, "g0"))
        assertEquals("a", HomeGroups.remove("a,b", "b"))
    }
}
