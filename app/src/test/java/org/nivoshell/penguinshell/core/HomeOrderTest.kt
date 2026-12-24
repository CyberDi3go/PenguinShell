// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.core

import org.junit.Assert.*
import org.junit.Test

class HomeOrderTest {
    @Test fun acceptsTheIdentifiersOfHomeAndNothingElse() {
        assertEquals("", HomeOrder.parse(" none "))
        assertEquals("org.example.mail,@group/mi-red,@widget/ram,terminal",
            HomeOrder.parse("org.example.mail, @group/mi-red,,@widget/ram,terminal,terminal"))
        assertNull(HomeOrder.parse("a b"))
        assertNull(HomeOrder.parse("a\nb"))
        assertNull(HomeOrder.parse((0..200).joinToString(",") { "a$it" }))
    }

    @Test fun whatNobodyHasPlacedGoesLastInItsUsualOrder() {
        assertEquals(listOf("a", "b", "c"), HomeOrder.arrange(listOf("a", "b", "c"), ""))
        assertEquals(listOf("c", "a", "b", "d"), HomeOrder.arrange(listOf("a", "b", "c", "d"), "c,gone,a"))
    }

    @Test fun somethingThatIsAwayKeepsItsPlace() {
        // "b" belongs to a paused profile while the user swaps the other two.
        val stored = HomeOrder.merge("a,b,c", listOf("c", "a"))
        assertEquals("c,b,a", stored)
        assertEquals(listOf("c", "b", "a"), HomeOrder.arrange(listOf("a", "b", "c"), stored))
        assertEquals("a,b", HomeOrder.merge("", listOf("a", "b")))
        assertNotNull(HomeOrder.parse(HomeOrder.merge((1..120).joinToString(",") { "old$it" }, (1..60).map { "new$it" })))
    }

    @Test fun aRenamedGroupStaysWhereItWas() {
        assertEquals("a,@group/y,b", HomeOrder.rename("a,@group/x,b,@group/y", "@group/x", "@group/y"))
        assertEquals("", HomeOrder.rename("", "@group/x", "@group/y"))
    }
}
