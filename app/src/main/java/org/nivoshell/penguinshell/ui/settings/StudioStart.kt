// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.core.AppMatcher

internal object StudioStart {
    const val TITLE = "Inicio predeterminado"
    const val TERMINAL = "Terminal"
    const val DESKTOP = "Interfaz Xfce"

    private val keywords by lazy {
        listOf(
            TITLE, TERMINAL, DESKTOP, "modo móvil", "abrir móvil",
            "al abrir PenguinShell", "pantalla de inicio", "inicio automático", "botón de inicio", "home", "modo de inicio",
            "arranque", "abrir por defecto", "por defecto", "predeterminado", "predeterminada",
            "modo predeterminado", "modo por defecto", "modo terminal", "modo interfaz",
            "iniciar en xfce", "iniciar en terminal", "iniciar en interfaz", "interfaz gráfica",
            "terminal predeterminada", "interfaz predeterminada", "launcher", "escritorio", "xfce"
        ).map(AppMatcher::norm)
    }

    fun matches(query: String): Boolean {
        val q = AppMatcher.norm(query)
        return q.isEmpty() || (q.length >= 2 && keywords.any { it.startsWith(q) })
    }
}
