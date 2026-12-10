/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.api.LinuxPhase
import io.github.cyberdi3go.penguinshell.ui.terminal.BackgroundTapPolicy
import io.github.cyberdi3go.penguinshell.ui.terminal.ExtraKeys
import io.github.cyberdi3go.penguinshell.ui.terminal.RightTapEnter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** nano/TUI — teclas crudas al pty, pantalla alternativa y doble toque reservado. */
class R21NanoTuiTest {

    @Test fun ctrlXAndCtrlCAreRawBytes() {
        assertEquals("\u0018", SessionKeys.ctrl('x'))
        assertEquals("\u0018", SessionKeys.ctrl('X'))
        assertEquals("\u0003", SessionKeys.ctrl('c'))
        assertEquals("\u0003", SessionKeys.ctrl('C'))
        assertEquals("\u000c", SessionKeys.ctrl('l'))
        assertEquals("\u0017", SessionKeys.ctrl('w'))
        assertEquals("\u0012", SessionKeys.ctrl('r'))
    }

    @Test fun backspaceIsDel() {
        assertEquals(0x7f, SessionKeys.BACKSPACE[0].code)
    }

    @Test fun fullscreenDoesNotOwnTheLocalLine() {
        assertFalse(LocalLine.owns(true, LinuxPhase.BUSY, fullScreen = true, password = false))
        assertFalse(LocalLine.owns(true, LinuxPhase.FREE, fullScreen = true, password = false))
        assertFalse(LocalLine.owns(true, LinuxPhase.BUSY, fullScreen = false, password = false))
        assertTrue(LocalLine.owns(true, LinuxPhase.FREE, fullScreen = false, password = false))
    }

    @Test fun ctrlLettersGoToPtyInTui() {
        val tui = LocalLine.owns(true, LinuxPhase.BUSY, fullScreen = true, password = false)
        assertFalse(tui)
        assertTrue(LocalLine.ctrlGoesToPty('x', tui, true))
        assertTrue(LocalLine.ctrlGoesToPty('c', tui, true))
        assertTrue(LocalLine.ctrlGoesToPty('l', tui, false))
 // En el prompt, Ctrl+X no va al pty (el campo puede cortar); Ctrl+C sí se maneja en local.
        val prompt = LocalLine.owns(true, LinuxPhase.FREE, false, false)
        assertTrue(prompt)
        assertFalse(LocalLine.ctrlGoesToPty('x', prompt, true))
        assertFalse(LocalLine.ctrlGoesToPty('c', prompt, false))
    }

    @Test fun backspaceOnEmptyTuiLineGoesToSession() {
        assertTrue(SessionKeys.backspaceGoesToSession(linux = true, localText = ""))
        assertFalse(SessionKeys.backspaceGoesToSession(linux = true, localText = "x"))
    }

    @Test fun sentinelDeleteOnEmptyLineIsBackspace() {
        val c = SessionSentinel.unwrap(
            SessionSentinel.Field("", 0, 0),
            previousLocal = "",
        )
        assertTrue(c.backspace)
 // NBSP: los IME lo borran; ZWSP a menudo se ignoraba y nano no recibía DEL.
        assertEquals('\u00A0', SessionSentinel.CHAR)
    }

    @Test fun extraKeysTypedCharThenCtrlX() {
        val old = io.github.cyberdi3go.penguinshell.ui.terminal.EditLine("", 0)
        assertEquals('x', ExtraKeys.typedChar(old, "x"))
        assertEquals('c', ExtraKeys.typedChar(old, "c"))
        assertEquals("\u0018", SessionKeys.ctrl(ExtraKeys.typedChar(old, "x")!!))
        assertEquals("\u0003", SessionKeys.ctrl(ExtraKeys.typedChar(old, "c")!!))
    }

    @Test fun rightTapAndGhostStayOffInFullscreen() {
        assertFalse(RightTapEnter.atPrompt(true, LinuxPhase.BUSY, fullScreen = true, password = false))
        assertFalse(RightTapEnter.atPrompt(true, LinuxPhase.FREE, fullScreen = true, password = false))
        assertFalse(
            RightTapEnter.shouldExecute(
                splitHalves = true, x = 800f, width = 1080f, lineBlank = false, atPrompt = false,
            ),
        )
    }

    @Test fun altScreenEnterAndExitAreDetected() {
        val s = AltScreenSplitter()
        val enter = s.feed("\u001B[?1049hhello")
        assertTrue(enter.any { it == AltScreenSplitter.Part.Enter })
        assertTrue(enter.any { it is AltScreenSplitter.Part.Alt && it.text.contains("hello") })
        val exit = s.feed("\u001B[?1049l")
        assertTrue(exit.any { it == AltScreenSplitter.Part.Exit })
 // También 1047 / 47, por si el terminfo del guest no usa 1049.
        val s2 = AltScreenSplitter()
        assertTrue(s2.feed("\u001B[?1047h").contains(AltScreenSplitter.Part.Enter))
        val s3 = AltScreenSplitter()
        assertTrue(s3.feed("\u001B[?47h").contains(AltScreenSplitter.Part.Enter))
    }

    @Test fun screenFlushIsImmediateOnEnterOrExit() {
        assertTrue(ScreenBurst.flushImmediately(enteringOrLeaving = true))
        assertFalse(ScreenBurst.flushImmediately(enteringOrLeaving = false)) // sin pintado de borde inicial
    }

    @Test fun doubleTapIsReservedAndDoesNotCountAsSecondTap() {
        assertTrue(BackgroundTapPolicy.isDoubleTap(200, 2f, timeoutMs = 300, slopPx = 16f))
        assertFalse(BackgroundTapPolicy.isDoubleTap(800, 2f, timeoutMs = 300, slopPx = 16f))
        assertFalse(BackgroundTapPolicy.isDoubleTap(100, 80f, timeoutMs = 300, slopPx = 16f))
 // Un toque a la derecha puede ser Intro; el segundo (doble toque) no.
        val first = RightTapEnter.shouldExecute(true, 800f, 1080f, lineBlank = false, atPrompt = true)
        val secondIsDouble = BackgroundTapPolicy.isDoubleTap(180, 1f, 300, 16f)
        assertTrue(first)
        assertTrue(secondIsDouble)
    }
}
