/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.api.LinuxProvider
import io.github.cyberdi3go.penguinshell.api.NoLinuxProvider
import io.github.cyberdi3go.penguinshell.api.SessionPredictor
import io.github.cyberdi3go.penguinshell.api.ShellSession
import io.github.cyberdi3go.penguinshell.ui.fake.FakeShellSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** predicción en gris en la sesión Linux, OSC 7 (cwd) y Tab. */
class SessionPredictorTest {

 // ------------------------------------------------------------ historial en memoria

    @Test fun historyPredictsMostRecentByPrefix() {
        val h = DefaultSessionPredictor()
        h.record("apt update")
        h.record("apt install git")
        h.record("ls -la")
        assertEquals(" install git", h.predict("apt", null))
        assertEquals("pdate", h.predict("apt u", null))
        assertEquals("s -la", h.predict("l", null))
        assertNull(h.predict("apt update", null)) // ya completa
        assertNull(h.predict("git", null))
    }

    @Test fun historyRepeatedEntryBecomesNewest() {
        val h = DefaultSessionPredictor()
        h.record("apt install git")
        h.record("apt update")
        h.record("apt install git  ")
        assertEquals("install git", h.predict("apt ", null))
        assertEquals(listOf("apt update", "apt install git"), h.entries)
    }

    @Test fun historyIgnoresBlankAndEmptyLines() {
        val h = DefaultSessionPredictor()
        h.record("")
        h.record("   ")
        h.record("a\nb")
        assertTrue(h.entries.isEmpty())
        h.record("apt update")
        assertNull(h.predict("", null))
        assertNull(h.predict("   ", null))
    }

    @Test fun historyIsBounded() {
        val h = DefaultSessionPredictor(maxEntries = 3)
        (1..5).forEach { h.record("cmd$it") }
        assertEquals(listOf("cmd3", "cmd4", "cmd5"), h.entries)
    }

 // ------------------------------------------------------------ compuesto

    @Test fun compositeTriesLogicFirstThenHistory() {
        val h = DefaultSessionPredictor().apply { record("apt upgrade") }
        val logic = SessionPredictor { line, _ -> if (line == "apt u") "pdate" else null }
        val c = CompositeSessionPredictor(logic, h)
        assertEquals("pdate", c.predict("apt u", null))
        assertEquals("grade", c.predict("apt up", null)) // LÓGICA no sabe: historial
        assertNull(c.predict("zzz", null))
    }

    @Test fun compositeSkipsNullFailingAndInvalidPredictors() {
        val h = DefaultSessionPredictor().apply { record("git status") }
        val boom = SessionPredictor { _, _ -> throw IllegalStateException("x") }
        val empty = SessionPredictor { _, _ -> "" }
        val ctrl = SessionPredictor { _, _ -> "us\n" }
        val c = CompositeSessionPredictor(null, boom, empty, ctrl, h)
        assertEquals(" status", c.predict("git", null))
        assertNull(CompositeSessionPredictor().predict("git", null))
    }

    @Test fun compositeNeverPredictsOnBlankLine() {
        var called = false
        val logic = SessionPredictor { _, _ -> called = true; "x" }
        val c = CompositeSessionPredictor(logic)
        assertNull(c.predict("", "/root"))
        assertNull(c.predict("  ", "/root"))
        assertTrue(!called)
    }

    @Test fun compositePassesCwd() {
        var seen: String? = "unset"
        val c = CompositeSessionPredictor(SessionPredictor { _, cwd -> seen = cwd; null })
        c.predict("cd ", "/home/user")
        assertEquals("/home/user", seen)
    }

    @Test fun providerPredictorDefaultsToNull() {
        assertNull(NoLinuxProvider.predictor)
        val p = object : LinuxProvider {
            override fun available() = false
            override fun open(): ShellSession? = null
        }
        assertNull(p.predictor)
    }

 // ------------------------------------------------------------ OSC 7

    @Test fun osc7ParsesAndDecodesPath() {
        assertEquals("/root", Osc7.parse("7;file://localhost/root"))
        assertEquals("/home/user/My files", Osc7.parse("7;file://box/home/user/My%20files"))
        assertEquals("/tmp/año", Osc7.parse("7;file:///tmp/a%C3%B1o"))
        assertEquals("/tmp/a+b", Osc7.parse("7;file://h/tmp/a+b"))
        assertNull(Osc7.parse("0;title"))
        assertNull(Osc7.parse("7;http://h/x"))
        assertNull(Osc7.parse("7;file://hostonly"))
        assertNull(Osc7.parse("7;file://h/bad%2"))
        assertNull(Osc7.parse("7;file://h/bad%zz"))
        assertNull(Osc7.parse("7;file://h/a%0Ab"))
    }

    @Test fun stripperDeliversOscSplitAcrossChunksAndHidesIt() {
        val got = mutableListOf<String>()
        val s = AnsiStripper(markers = true) { got += it }
        val out = StringBuilder()
        out.append(s.feed("a\u001b]7;file://h/ho"))
        out.append(s.feed("me/di%20ego\u001b"))
        out.append(s.feed("\\b\u001b]0;title\u0007c"))
        out.append(s.feed("\u009d7;file://h/x\u009cd"))
        assertEquals("abcd", out.toString())
        assertEquals(listOf("7;file://h/home/di%20ego", "0;title", "7;file://h/x"), got)
    }

    @Test fun stripperDropsBrokenOrOversizedOsc() {
        val got = mutableListOf<String>()
        val s = AnsiStripper { got += it }
        assertEquals("ok", s.feed("\u001b]7;file://h/a\u001bZrest\u0007ok"))
        assertEquals("ok", s.feed("\u001b]7;" + "x".repeat(AnsiStripper.MAX_OSC + 10) + "\u0007ok"))
        assertEquals("", s.feed("\u001bP1;2|data\u001b\\"))
        assertTrue(got.isEmpty())
    }

 // ------------------------------------------------------------ controlador: cwd, Tab, Intro

    private class Sink : LinuxSessionController.Sink {
        override fun onOutput(chunk: LineChunk) = Unit
        override fun onEnded(lastLine: String?) = Unit
    }

    private fun withController(
        predictor: SessionPredictor? = null,
        block: (LinuxSessionController, FakeShellSession) -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val session = FakeShellSession()
            val c = LinuxSessionController(session, scope, MutableStateFlow(80 to 24), Sink(), predictor, providerEcho = { true })
            c.start()
            block(c, session)
        } finally {
            scope.cancel()
        }
    }

    @Test fun controllerTracksCwdFromOsc7() = withController { c, s ->
        assertNull(c.cwd)
        s.emit("\u001b]7;file://localhost/et")
        s.emit("c/apt\u0007root@localhost:/etc/apt# ")
        assertEquals("/etc/apt", c.cwd)
        s.emit("\u001b]7;file://localhost/root\u001b\\")
        assertEquals("/root", c.cwd)
    }

    @Test fun controllerPassesCwdToLogicPredictor() {
        var seen: String? = null
        withController(SessionPredictor { _, cwd -> seen = cwd; "pdate" }) { c, s ->
            s.emit("\u001b]7;file://h/var/log\u0007")
            assertEquals("pdate", c.predict("apt u"))
            assertEquals("/var/log", seen)
        }
    }

    @Test fun tabWithPredictionInsertsLocallyAndSendsNothing() = withController { c, s ->
        assertEquals("apt update", c.acceptOrTab("apt u", "pdate"))
        assertTrue(s.written.isEmpty())
    }

    @Test fun tabWithoutPredictionSendsTabToPty() = withController { c, s ->
        assertNull(c.acceptOrTab("apt u", null))
        assertNull(c.acceptOrTab("", ""))
        assertNull(c.acceptOrTab("x", "bad\n"))
        assertEquals(listOf("apt u\t", "\t", "x\t"), s.written)
    }

    @Test fun enterRecordsHistoryAndFeedsPrediction() = withController { c, s ->
        assertNull(c.predict("apt"))
        c.enter("apt update")
        c.enter("")
        assertEquals(listOf("apt update\n", "\n"), s.written)
        assertEquals(" update", c.predict("apt"))
        val full = c.acceptOrTab("apt", c.predict("apt"))
        assertEquals("apt update", full)
        assertEquals(2, s.written.size)
    }

    @Test fun logicPredictorWinsOverSessionHistory() =
        withController(SessionPredictor { line, _ -> if (line == "apt") " full-upgrade" else null }) { c, _ ->
            c.enter("apt update")
            assertEquals(" full-upgrade", c.predict("apt"))
            assertEquals("pdate", c.predict("apt u"))
        }

    @Test fun noPredictionAfterSessionEnds() = withController { c, s ->
        c.enter("ls -la")
        s.end()
        assertNull(c.predict("ls"))
        c.enter("ignored")
        assertEquals(listOf("ls -la\n"), s.written)
    }

 // ------------------------------------------------------------ suspensión (sincronía con readline)

    @Test fun tabWithoutPredictionSuspendsUntilEnter() = withController { c, s ->
        c.enter("apt update")
        assertNull(c.acceptOrTab("ap", null)) // manda "ap\t"
        assertTrue(c.predictionSuspended)
        assertNull(c.predict("apt"))
 // Suspendida: Tab sigue mandando \t aunque la UI tuviera un sufijo viejo.
        assertNull(c.acceptOrTab("", " update"))
        assertEquals(listOf("apt update\n", "ap\t", "\t"), s.written)
        c.enter("")
        assertTrue(!c.predictionSuspended)
        assertEquals(" update", c.predict("apt"))
    }

    @Test fun arrowsSuspendAndCtrlCResumes() = withController { c, _ ->
        c.enter("ls -la")
        for (arrow in listOf(SessionKeys.UP, SessionKeys.DOWN, SessionKeys.LEFT, SessionKeys.RIGHT, "\u001bOA")) {
            c.send(arrow)
            assertTrue(arrow, c.predictionSuspended)
            assertNull(c.predict("ls"))
            c.interrupt()
            assertTrue(!c.predictionSuspended)
            assertEquals(" -la", c.predict("ls"))
        }
    }

    @Test fun ctrlCSendsOnlyInterrupt() = withController { c, s ->
        c.interrupt()
        assertEquals(listOf("\u0003"), s.written)
    }

    @Test fun lastControlInChunkWins() = withController { c, _ ->
        c.send("ls\t\n")
        assertTrue(!c.predictionSuspended)
        c.send("\u0003\u001b[A")
        assertTrue(c.predictionSuspended)
        c.send("x\r")
        assertTrue(!c.predictionSuspended)
        c.send("\u000c") // Ctrl-L no cambia nada
        assertTrue(!c.predictionSuspended)
    }
}
