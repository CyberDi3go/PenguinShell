/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.fake

import io.github.cyberdi3go.penguinshell.api.ShellSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** Sesión Linux falsa para tests y capturas: guarda lo escrito y deja inyectar salida y el final. */
class FakeShellSession(running: Boolean = true) : ShellSession {
    private val _output = MutableSharedFlow<String>(extraBufferCapacity = 64)
    private val _running = MutableStateFlow(running)

    val written = mutableListOf<String>()
    val sizes = mutableListOf<Pair<Int, Int>>()
    var closed = false
        private set

    override val output: Flow<String> = _output.asSharedFlow()
    override val isRunning: StateFlow<Boolean> = _running.asStateFlow()

    override fun write(text: String) {
        written += text
    }

    override fun resize(cols: Int, rows: Int) {
        sizes += cols to rows
    }

    override fun close() {
        closed = true
        _running.value = false
    }

    /** Simula salida del pty. */
    fun emit(text: String) {
        _output.tryEmit(text)
    }

    fun start() {
        _running.value = true
    }

    /** Simula que el shell termina (`exit`, Ctrl+D). */
    fun end() {
        _running.value = false
    }
}
