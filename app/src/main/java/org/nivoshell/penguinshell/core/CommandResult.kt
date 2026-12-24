/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/** Línea de salida con su tipo, para que la UI la pinte con el color que toque. */
data class OutputLine(val text: String, val kind: Kind = Kind.STDOUT) {
    enum class Kind { STDOUT, STDERR, INFO }
}

/** Resultado de ejecutar un comando. El código sigue la convención POSIX (0 = éxito). */
data class CommandResult(
    val lines: List<OutputLine> = emptyList(),
    val exitCode: Int = 0,
 /** Acción especial que la UI debe aplicar tras el comando. */
    val action: Action = Action.NONE,
 /** Argumento de la acción (themeId, topic de man, …). */
    val actionArg: String? = null,
) {
    enum class Action {
        NONE,
        CLEAR_SCREEN,
        OPEN_SETTINGS,
        OPEN_MANUAL,
        SET_THEME,
 /** Pedir POST_NOTIFICATIONS; actionArg = línea a reintentar una vez. */
        REQUEST_NOTIFICATIONS,
 /** Guardar la terminal como PNG (UI, por SAF). */
        CAPTURE_TERMINAL,
 /** Abrir la paleta (UI). */
        OPEN_PALETTE,
 /** Abrir el selector SAF para `config import` (UI → TerminalEngine.importConfig). */
        PICK_CONFIG_FILE,
 /** Abrir el monitor moderno `btop` (UI, pantalla completa). */
        OPEN_BTOP,
 /** Abrir el monitor clásico `htop` (UI, pantalla completa). */
        OPEN_HTOP,
 /** Abrir la animación `cmatrix` (UI, pantalla completa). */
        OPEN_CMATRIX,
 /** Abrir `pipes` (actionArg = "pipes,style"). */
        OPEN_PIPES,
 /** Abrir `cbonsai` (actionArg = "live,infinite,blossom"). */
        OPEN_BONSAI,
 /** Abrir `tty-clock` (actionArg = color). */
        OPEN_TTY_CLOCK,
 /** 1.2.9: `sl` animado a pantalla completa (fotogramas en SlFrames). */
        OPEN_SL,
 /** 1.2.11: `config export file`: «Guardar como» (SAF); actionArg = texto del archivo. */
        EXPORT_CONFIG_FILE,
        /** Panel de administración; actionArg = «servidores», «ordenes», «red» o «ir\tnombre\tacción\torden». */
        OPEN_ADMIN,
        /** Buscar en la salida de la terminal; actionArg = texto inicial. */
        FIND_OUTPUT,
        /** Copiar la salida de una orden; actionArg = «todo» o cuántas órdenes atrás. */
        COPY_OUTPUT,
 /** `linux*`: la UI pide la sesión a AppDependencies.linuxProvider. */
        OPEN_LINUX,
    }

    companion object {
        fun ok(vararg text: String) =
            CommandResult(text.map { OutputLine(it) })

        fun info(vararg text: String) =
            CommandResult(text.map { OutputLine(it, OutputLine.Kind.INFO) })

        fun error(text: String, code: Int = 1) =
            CommandResult(listOf(OutputLine(text, OutputLine.Kind.STDERR)), exitCode = code)

        val EMPTY = CommandResult()
    }
}
