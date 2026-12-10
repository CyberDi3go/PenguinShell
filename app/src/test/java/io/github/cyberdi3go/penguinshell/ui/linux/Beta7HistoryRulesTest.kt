/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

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

/** el predictor y la sesión Linux aplican las reglas del historial. */
class R7HistoryRulesTest {
    private object NoSink : LinuxSessionController.Sink {
        override fun onOutput(chunk: LineChunk) = Unit
        override fun onEnded(lastLine: String?) = Unit
    }

    private fun with(echo: () -> Boolean?, block: (LinuxSessionController, FakeShellSession, DefaultSessionPredictor) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val fake = FakeShellSession()
            val hist = DefaultSessionPredictor()
            val c = LinuxSessionController(fake, scope, MutableStateFlow(80 to 24), NoSink, null, providerEcho = echo, history = hist)
            c.start()
            block(c, fake, hist)
        } finally {
            scope.cancel()
        }
    }

    @Test fun predictorIgnoresLeadingSpace() {
        val h = DefaultSessionPredictor()
        h.record(" secret-command --token=abc")
        h.record("\tother")
        h.record("ls")
        assertEquals(listOf("ls"), h.entries)
        assertNull(h.predict("secret", null))
        assertNull(h.predict("other", null))
    }

    @Test fun enterWithEchoOnIsRecorded() = with({ true }) { c, s, h ->
        c.enter("apt update")
        assertEquals(listOf("apt update\n"), s.written)
        assertEquals(listOf("apt update"), h.entries)
    }

    @Test fun enterWithEchoOffIsSentButNeverRecorded() = with({ false }) { c, s, h ->
        c.enter("hunter2")
        assertEquals(listOf("hunter2\n"), s.written) // se manda al programa, pero no se guarda
        assertTrue(h.entries.isEmpty())
        assertNull(h.predict("hun", null))
    }

    @Test fun enterWithUnknownEchoIsNotRecordedFailClosed() = with({ null }) { c, s, h ->
        c.enter("maybe-a-password")
        assertEquals(1, s.written.size)
        assertTrue(h.entries.isEmpty())
    }

    @Test fun enterWithLeadingSpaceIsNotRecordedEvenWithEchoOn() = with({ true }) { c, _, h ->
        c.enter(" ls -la")
        assertTrue(h.entries.isEmpty())
        c.enter("ls -la")
        assertEquals(listOf("ls -la"), h.entries)
    }

    @Test fun echoFlippingBetweenLinesIsEvaluatedEveryTime() {
        var echo: Boolean? = true
        with({ echo }) { c, _, h ->
            c.enter("sudo true")
            echo = false
            c.enter("my-password")
            echo = true
            c.enter("ls")
            assertEquals(listOf("sudo true", "ls"), h.entries)
        }
    }
}
