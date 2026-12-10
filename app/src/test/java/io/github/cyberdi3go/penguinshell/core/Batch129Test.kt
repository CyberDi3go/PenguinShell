/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import io.github.cyberdi3go.penguinshell.commands.NameKind
import io.github.cyberdi3go.penguinshell.commands.TypeCommand
import io.github.cyberdi3go.penguinshell.commands.WhichCommand
import io.github.cyberdi3go.penguinshell.core.HistoryExpansion.Result.Expanded
import io.github.cyberdi3go.penguinshell.core.HistoryExpansion.Result.Fail
import io.github.cyberdi3go.penguinshell.core.HistoryExpansion.Result.None
import io.github.cyberdi3go.penguinshell.data.ConfigSchema
import io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch129Test {
    private val h = listOf("apps", "open maps", "calc 2+2", "open camera")
    private fun ex(l: String) = HistoryExpansion.expand(l, h)

    @Test fun historyExpansion() {
        assertEquals(Expanded("open camera"), ex("!!"))
        assertEquals(Expanded("open camera | grep x"), ex("!! | grep x"))
        assertEquals(Expanded("open maps"), ex("!2"))
        assertEquals(Expanded("calc 2+2"), ex("!-2"))
        assertEquals(Expanded("open camera"), ex("!open"))
        assertEquals(Expanded("calc 2+2*3"), ex("!3*3"))
        assertEquals(Expanded("apps| wc -l"), ex("!ap| wc -l"))
        assertTrue(ex("!99") is Fail)
        assertTrue(ex("!0") is Fail)
        assertTrue(ex("!-9") is Fail)
        assertTrue(ex("!zz") is Fail)
        assertTrue(HistoryExpansion.expand("!!", emptyList()) is Fail)
        for (l in listOf("!", "! x", "apps", "calc 5!", "!=", "a!!")) assertEquals(l, None, ex(l))
    }

    @Test fun aliasConArgumentos() {
        assertEquals(listOf("open", "maps"), LineParser.withArgs(listOf("open", "$1"), listOf("maps")))
        assertEquals(listOf("search", "a", "b"), LineParser.withArgs(listOf("search", "$@"), listOf("a", "b")))
        assertEquals(listOf("echo", "a b!", "2"), LineParser.withArgs(listOf("echo", "$*!", "$#"), listOf("a", "b")))
        assertEquals(listOf("echo", "x"), LineParser.withArgs(listOf("echo", "$2", "x"), listOf("a")))
        assertEquals(listOf("open", "a", "b"), LineParser.withArgs(listOf("open"), listOf("a", "b")))
        assertEquals(listOf("echo", "\$HOME"), LineParser.withArgs(listOf("echo", "\$HOME"), emptyList()))
        val r = LineParser.parse("g maps extra", isBuiltin = { it == "open" }, resolveAlias = { if (it == "g") "open \$1" else null })
        assertEquals(LineParser.Result.Ok("open", listOf("maps")), r)
        val r2 = LineParser.parse("o maps", isBuiltin = { it == "open" }, resolveAlias = { if (it == "o") "open" else null })
        assertEquals(LineParser.Result.Ok("open", listOf("maps")), r2)
    }

    @Test fun typeYWhich() {
        val maps = AppMatcher.App("Maps", "com.google.android.apps.maps")
        fun k(n: String) = NameKind.of(n,
            builtin = { mapOf("ls" to "ls", "remind" to "notify")[it] },
            alias = { if (it == "yt") "open youtube" else null },
            apps = { listOf(maps) })
        assertEquals("ls is a built-in command", TypeCommand.describe("ls", k("ls")))
        assertEquals("remind is a built-in command (same as notify)", TypeCommand.describe("remind", k("remind")))
        assertEquals("yt is aliased to 'open youtube'", TypeCommand.describe("yt", k("yt")))
        assertEquals("maps opens the app Maps (com.google.android.apps.maps)", TypeCommand.describe("maps", k("maps")))
        assertNull(TypeCommand.describe("zz", k("zz")))
        assertEquals("built-in", WhichCommand.short(k("ls")))
        assertEquals("alias: open youtube", WhichCommand.short(k("yt")))
        assertEquals(maps.packageName, WhichCommand.short(k("maps")))
        assertNull(WhichCommand.short(k("zz")))
    }

    @Test fun slFrames() {
        for (cols in listOf(1, 20, 40, 200)) {
            for (s in 0..SlFrames.steps(cols)) {
                val f = SlFrames.frame(cols, s)
                assertEquals(SlFrames.HEIGHT, f.size)
                assertTrue(f.all { it.length <= cols })
            }
            assertTrue(SlFrames.frame(cols, 0).all { it.isBlank() })
            assertTrue(SlFrames.frame(cols, SlFrames.steps(cols)).all { it.isBlank() })
        }
        assertTrue(SlFrames.frame(80, 40).any { it.contains("O=====O") })
    }

    @Test fun scrollback() {
        val k = ConfigSchema.find("scrollback")!!
        assertEquals("5000", k.default())
        assertEquals("2000", k.parse(" 2000 "))
        assertNull(k.parse("100"))
        assertNull(k.parse("999999"))
        assertNull(k.parse("abc"))
        assertEquals(1000, k.set(TerminalSettings(), "1000").scrollback)
        assertEquals(500, SettingsStoreImpl.sanitize(TerminalSettings(scrollback = 3)).scrollback)
        assertEquals(20000, SettingsStoreImpl.sanitize(TerminalSettings(scrollback = Int.MAX_VALUE)).scrollback)
    }
}
