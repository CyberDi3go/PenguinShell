/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

import androidx.compose.ui.text.input.TextFieldValue
import org.nivoshell.penguinshell.ui.LineKind
import org.nivoshell.penguinshell.ui.TermLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** gestos de la línea de órdenes (sin fila de teclas extra) y predicción en gris. */
class LineGesturesTest {
    @Test fun disablingHintsHidesThePendingCompletionOnTheSameInput() {
        assertEquals("dg-open", SuggestionView.ghost("x", "xdg-open"))
        assertEquals("", SuggestionView.ghost("x", "xdg-open", enabled = false))
        assertEquals("dg-open", SuggestionView.ghost("x", "xdg-open", enabled = true))
    }

    private val t = 32f
    private val cw = 10f

    private fun tracker(onText: Boolean) = LineGestureTracker(thresholdPx = t, charWidthPx = cw, startsOnText = onText)

    @Test fun swipeRightOffTextIsTab() {
        val g = tracker(onText = false)
        assertEquals(emptyList<LineStep>(), g.onMove(20f, 0f))
        assertEquals(listOf(LineStep.Tab), g.onMove(20f, 2f))
        assertEquals(emptyList<LineStep>(), g.onMove(200f, 0f)) // una sola vez por gesto
        assertTrue(g.claimed)
    }

    @Test fun swipeLeftOffTextDeletesWord() {
        assertEquals(listOf(LineStep.DeleteWord), tracker(false).onMove(-40f, 0f))
    }

    @Test fun dragOnTextMovesCursorPerChar() {
        val g = tracker(onText = true)
        assertEquals(emptyList<LineStep>(), g.onMove(5f, 0f)) // por debajo del umbral
        assertEquals(listOf(LineStep.Cursor(1)), g.onMove(10f, 0f)) // 15 px = 1 carácter
        assertEquals(LineGestureTracker.Axis.CURSOR, g.axis)
        assertEquals(listOf(LineStep.Cursor(3)), g.onMove(25f, 0f)) // resto 5 + 25 = 30 px → 3
    }

    @Test fun dragOnTextAccumulatesExactly() {
        val g = tracker(onText = true)
        val steps = listOf(12f, 8f, 9f, -30f, -1f).flatMap { g.onMove(it, 0f) }
 // 12 → +1 (resto 2) · 8 → +1 (resto 0) · 9 → 0 (9) · -30 → -2 (resto -1) · -1 → 0 (-2)
        assertEquals(listOf(LineStep.Cursor(1), LineStep.Cursor(1), LineStep.Cursor(-2)), steps)
        assertEquals(emptyList<LineStep>(), g.onUp(velocityX = 50f))
    }

    @Test fun flingOnTextUndoesCursorAndTabs() {
        val g = tracker(onText = true)
        g.onMove(25f, 0f) // +2
        g.onMove(20f, 0f) // +2
        assertEquals(listOf(LineStep.Cursor(-4), LineStep.Tab), g.onUp(velocityX = 5000f))
    }

    @Test fun slowDragOnTextIsNotTab() {
        val g = tracker(onText = true)
        g.onMove(60f, 0f)
        assertEquals(emptyList<LineStep>(), g.onUp(velocityX = 100f))
    }

    @Test fun flingLeftIsNeverTab() {
        val g = tracker(onText = true)
        g.onMove(-60f, 0f)
        assertEquals(emptyList<LineStep>(), g.onUp(velocityX = -5000f))
    }

    @Test fun verticalSwipeBrowsesHistoryRepeatedly() {
        val g = tracker(onText = true)
        assertEquals(listOf(LineStep.HistoryPrev), g.onMove(0f, -40f))
        assertEquals(listOf(LineStep.HistoryPrev), g.onMove(2f, -33f))
        assertEquals(emptyList<LineStep>(), g.onMove(0f, 10f))
        assertEquals(listOf(LineStep.HistoryNext), g.onMove(0f, 30f))
        assertEquals(emptyList<LineStep>(), g.onUp(velocityX = 5000f)) // un gesto vertical no hace Tab
    }

    @Test fun diagonalDoesNothing() {
        val g = tracker(onText = false)
        assertEquals(emptyList<LineStep>(), g.onMove(40f, 40f))
        assertFalse(g.claimed)
    }

    @Test fun holdArmsCtrlOnlyWithoutMovement() {
        val still = tracker(onText = true)
        still.onMove(2f, 1f)
        assertEquals(listOf(LineStep.ToggleCtrl), still.onHold())
        assertEquals(emptyList<LineStep>(), still.onMove(100f, 0f)) // tras Ctrl no se mueve nada
        assertEquals(emptyList<LineStep>(), still.onUp(5000f))

        val moved = tracker(onText = true)
        moved.onMove(20f, 0f)
        assertEquals(emptyList<LineStep>(), moved.onHold())

        val wobbly = tracker(onText = false)
        wobbly.onMove(0f, 20f) // movimiento sin llegar al umbral
        assertEquals(emptyList<LineStep>(), wobbly.onHold())
    }

    @Test fun isOnTextBounds() {
        fun on(x: Float, y: Float = 5f, len: Int = 4, lines: Int = 1) =
            LineGestureTracker.isOnText(x, y, len, textHeightPx = 20f, lastLineEndPx = 40f, lineCount = lines, charWidthPx = cw)
        assertTrue(on(0f))
        assertTrue(on(45f)) // margen de un carácter tras el final
        assertFalse(on(60f))
        assertFalse(on(10f, len = 0)) // línea vacía: no hay texto que arrastrar
        assertFalse(on(10f, y = 30f))
        assertTrue(on(200f, lines = 2))
    }

    @Test fun ghostIsTheMissingTailOnly() {
        assertEquals("ttery", SuggestionView.ghost("ba", "battery"))
        assertEquals("", SuggestionView.ghost("", "battery"))
        assertEquals("", SuggestionView.ghost("battery", "battery"))
        assertEquals("", SuggestionView.ghost("xy", "battery"))
        assertEquals("", SuggestionView.ghost("ba", null))
    }

 /**
 * con sugerencias de app y de comando en el estado, no hay fila de chips
 * ni el nombre de la app encima del prompt. El estilo de estos tests es JUnit en JVM
 * (sin Robolectric ni compose-ui-test; Paparazzi solo corre con -Pdesign).
 */
    @Test fun suggestionChipsRowIsNeverShown() {
        val state = TerminalUiState(
            lines = listOf(TermLine(1L, "help", LineKind.Command, prefix = "user@host:~$ ")),
            prompt = "user@host:~$ ",
            input = TextFieldValue("ap"),
            suggestions = listOf("open Camera", "apps"),
            prediction = "apps",
        )
        assertTrue("el estado trae la app y un comando", state.suggestions.contains("open Camera") && state.suggestions.contains("apps"))
        val screenFns = Class.forName("org.nivoshell.penguinshell.ui.terminal.TerminalScreenKt")
            .declaredMethods
            .map { it.name }
        assertTrue(
            "SuggestionsRow no debe existir: no se pinta ningún chip encima del prompt",
            screenFns.none { it.contains("SuggestionsRow", ignoreCase = true) },
        )
        assertTrue(
            "SuggestionView.items no debe existir: no se construyen chips de app",
            SuggestionView::class.java.declaredMethods.none { it.name == "items" },
        )
        val ghost = SuggestionView.ghost(state.input.text, state.prediction)
        assertEquals("ps", ghost)
        assertFalse(ghost.contains("Camera"))
        assertEquals("", SuggestionView.ghost(state.input.text, state.suggestions.first()))
        val abovePrompt = listOf(ghost) + state.lines.map { it.text }
        assertTrue(abovePrompt.none { it.contains("Camera") })
    }

}
