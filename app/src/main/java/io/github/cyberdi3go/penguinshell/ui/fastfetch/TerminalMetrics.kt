/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.fastfetch

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Columnas visibles de la terminal (ancho útil / ancho de un carácter monoespaciado).
 * Lo actualiza la pantalla de terminal; el motor lo lee para pasar `columns` a
 * [FastfetchFormatter.render] y a cualquier salida que quiera adaptarse al ancho.
 */
object TerminalMetrics {
    private val _columns = MutableStateFlow(40)
    val columns: StateFlow<Int> = _columns.asStateFlow()

    fun update(columns: Int) {
        if (columns > 0) _columns.value = columns
    }

    /** 2.0.0-alpha1: filas visibles de la salida (para `resize` del pty en la sesión Linux). */
    private val _rows = MutableStateFlow(24)
    val rows: StateFlow<Int> = _rows.asStateFlow()

    fun updateRows(rows: Int) {
        if (rows > 0) _rows.value = rows
    }
}
