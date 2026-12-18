/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * Un comando de la terminal. Cada implementación es pequeña, sin estado global
 * y no lanza excepciones hacia fuera: el motor las captura igualmente por seguridad.
 */
interface Command {
    /** Nombre principal, en minúsculas. */
    val name: String

    /** Alias que también lo invocan (por ejemplo, «salir» para «home»). */
    val aliases: List<String> get() = emptyList()

    /** Resumen de una línea para «help». */
    val summary: String

    /** Texto completo para «man». */
    val manual: String get() = summary

    /** Uso en una línea, por ejemplo «open <app>». */
    val usage: String get() = name

    fun execute(args: List<String>, ctx: CommandContext): CommandResult
}
