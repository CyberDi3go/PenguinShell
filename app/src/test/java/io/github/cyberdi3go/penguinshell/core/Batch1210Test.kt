package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.commands.TagCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch1210Test {
    @Test fun names() {
        assertEquals("games", AppTags.normName(" Games "))
        assertNull(AppTags.normName(""))
        assertNull(AppTags.normName("-x"))
        assertNull(AppTags.normName("a b"))
        assertNull(AppTags.normName("x".repeat(25)))
    }

    @Test fun addRemove() {
        val m = LinkedHashMap<String, MutableList<String>>()
        assertNull(AppTags.add(m, "games", "com.valve.steam"))
        assertNull(AppTags.add(m, "games", "com.valve.steam"))
        assertEquals(1, m["games"]!!.size)
        assertNotNull(AppTags.add(m, "games", "not a pkg"))
        assertTrue(AppTags.remove(m, "games", "com.valve.steam"))
        assertFalse(m.containsKey("games"))
        assertFalse(AppTags.remove(m, "games", "com.valve.steam"))
    }

    @Test fun limits() {
        val m = LinkedHashMap<String, MutableList<String>>()
        repeat(AppTags.MAX_GROUPS) { assertNull(AppTags.add(m, "g$it", "a.b")) }
        assertNotNull(AppTags.add(m, "extra", "a.b"))
        assertNull(AppTags.add(m, "g0", "a.c"))
    }

    @Test fun sanitize() {
        val s = AppTags.sanitize(mapOf("Games" to listOf("a.b", "a.b", "bad", "c.d"), "" to listOf("x.y"), "empty" to listOf("bad")))
        assertEquals(mapOf("games" to listOf("a.b", "c.d")), s)
    }

    @Test fun mutating() {
        assertTrue(MutatingCommands.isMutating("tag", listOf("games", "add", "steam")))
        assertTrue(MutatingCommands.isMutating("tag", listOf("games", "del")))
        assertFalse(MutatingCommands.isMutating("tag", listOf("games")))
        assertFalse(MutatingCommands.isMutating("tag", emptyList()))
    }

    @Test fun rows() {
        val r = TagCommand.rows(listOf(AppMatcher.App("Steam", "com.valve.steam")), 80)
        assertTrue(r.joinToString("\n").contains("Steam"))
    }

    @Test fun gestureKeys() {
        val k = io.github.cyberdi3go.penguinshell.data.ConfigSchema.find("gesture-tap2")!!
        assertEquals("none", k.default())
        assertEquals("none", k.parse(" NONE "))
        assertEquals("none", k.parse("clear"))
        assertEquals("none", k.parse("palette"))
        assertNull(k.parse("exit"))
        val s = k.set(io.github.cyberdi3go.penguinshell.api.TerminalSettings(), "palette")
        assertEquals("none", s.gestureDoubleTap)
        assertEquals("copy", io.github.cyberdi3go.penguinshell.data.ConfigSchema.find("gesture-hold")!!.default())
    }
}
