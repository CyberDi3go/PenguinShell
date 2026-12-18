/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureMapTest {
    private val registry = CommandsBootstrap.buildRegistry()
    private val isBuiltin: (String) -> Boolean = { registry.find(it) != null }

    @Test fun cadaGestoTieneEquivalente() {
        for (g in GestureMap.Gesture.values()) {
            if (g.action == GestureMap.Action.SELECT_TEXT) continue // selección del sistema
            if (g.action == GestureMap.Action.NONE) continue // doble toque reservado
 // acciones de interfaz sin orden: copiar línea (también en la paleta), pegar (menú del
 // sistema) y saltar al final (desplazar con el teclado físico: Fin).
            if (g.action in setOf(GestureMap.Action.COPY_LINE, GestureMap.Action.PASTE, GestureMap.Action.JUMP_END, GestureMap.Action.CLEAR_LINE)) continue
            assertTrue("$g sin orden ni tecla", g.command != null || g.key != null)
            g.command?.let { assertNotNull("$g → «$it» no está en el registro", registry.find(it)) }
        }
        assertNotNull(registry.find("palette"))
        assertNotNull(registry.find("clear"))
    }

    @Test fun ningunoQueCambiaAlgoSinIntro() {
        for (g in GestureMap.Gesture.values()) {
            if (g.runsWithoutEnter) {
                assertFalse("$g ejecuta sin Intro algo que cambia", g.mutates)
                assertFalse("$g → ${g.command}", MutatingCommands.isMutating(g.command!!, isBuiltin))
            }
        }
    }

    @Test fun panicoVaAHome() {
        val panic = GestureMap.forAction(GestureMap.Action.PANIC)
        assertEquals(2, panic.size)
        for (g in panic) {
            assertEquals("home", registry.find(g.command!!)!!.name)
            assertTrue(g.runsWithoutEnter)
        }
        for (c in GestureMap.PANIC_COMMANDS) assertEquals("home", registry.find(c)!!.name)
        assertEquals(800L, GestureMap.PANIC_THREE_FINGER_MS)
    }

    @Test fun mapeoDeAcciones() {
        assertEquals(GestureMap.Action.COMPLETE, GestureMap.Gesture.SWIPE_RIGHT_INPUT.action)
        assertEquals("TAB", GestureMap.Gesture.SWIPE_RIGHT_INPUT.key)
        assertEquals(GestureMap.Action.CLEAR_LINE, GestureMap.Gesture.SWIPE_LEFT_INPUT.action)
        assertEquals(GestureMap.Action.HISTORY_PREV, GestureMap.Gesture.SWIPE_UP_INPUT.action)
        assertEquals(GestureMap.Action.HISTORY_NEXT, GestureMap.Gesture.SWIPE_DOWN_INPUT.action)
        assertEquals("palette", GestureMap.Gesture.LONG_PRESS_BACKGROUND.command)
        assertEquals(GestureMap.Action.JUMP_END, GestureMap.Gesture.DOUBLE_TAP_BACKGROUND.action)
        assertEquals(null, GestureMap.Gesture.DOUBLE_TAP_BACKGROUND.command)
        assertEquals(GestureMap.Action.PASTE, GestureMap.Gesture.LONG_PRESS_INPUT.action)
        assertEquals(GestureMap.Action.COPY_LINE, GestureMap.Gesture.LONG_PRESS_OUTPUT.action)
    }

    @Test fun tocarSugerencia() {
        assertEquals(GestureMap.Tap.Run("open Google Maps"), GestureMap.onSuggestionTap("open Google Maps", isBuiltin))
        assertEquals(GestureMap.Tap.Fill("set user x"), GestureMap.onSuggestionTap("set user x", isBuiltin))
        for (s in listOf("home", "exit", "config import", "alias yt='open youtube'", "uninstall Maps", "history -c", "notes clear", "theme nord", "open", "config reset")) {
            assertTrue(s, GestureMap.onSuggestionTap(s, isBuiltin) is GestureMap.Tap.Fill)
        }
 // Un alias a algo que cambia también solo se escribe.
        val aliases = mapOf("bye" to "uninstall Maps")
        assertTrue(GestureMap.onSuggestionTap("bye", isBuiltin, aliases::get) is GestureMap.Tap.Fill)
    }

    @Test fun ordenesQueCambianAlgo() {
        val m = { l: String -> MutatingCommands.isMutating(l, isBuiltin) }
        for (l in listOf("set user x", "config import", "config apply", "config reset", "alias a=b", "unalias a",
            "uninstall X", "history -c", "notes add hola", "notes rm 1", "notes clear", "todo done 1", "theme nord",
            "fav add Maps", "export A=b", "unset A", "torch", "volume 10", "clip set hola")) {
            assertTrue(l, m(l))
        }
        for (l in listOf("set", "config", "config show", "alias", "history", "notes", "todo", "theme", "fav", "clear",
            "palette", "help", "home", "open Maps", "fastfetch", "clip get")) {
            assertFalse(l, m(l))
        }
        for (n in MutatingCommands.NAMES) {
            if (n in setOf("backup", "restore", "import")) continue // reservados por si llegan
            assertNotNull("$n no está en el registro", registry.find(n))
        }
    }

    @Test fun ayudaDeGestos() {
        val t = GestureHelp.text()
        assertTrue(t.contains("exit"))
        assertTrue(t.contains("palette"))
        assertTrue(t.contains("clear"))
        assertTrue(t.contains("TAB"))
        assertTrue(t.contains("settings"))
        assertEquals("exit: 3-finger hold or exit · settings: settings", GestureMap.LEGEND[1])
        assertTrue(ManualTexts.render(registry, "gestures").contains("exit"))
    }
}
