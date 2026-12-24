/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * Validación de los nombres de usuario y equipo del prompt (`set user`, `set host`).
 * Lógica pura: de 1 a 32 caracteres de [A-Za-z0-9._-], sin empezar por «-» ni «.».
 */
object NameRules {
    const val MAX = 32
    private val ALLOWED = Regex("[A-Za-z0-9._-]+")

    /** null si es válido; si no, el motivo en una línea. */
    fun reject(name: String): String? = when {
        name.isEmpty() -> "no puede estar vacío"
        name.length > MAX -> "máximo $MAX caracteres"
        !ALLOWED.matches(name) -> "solo letras, números, '.', '_' y '-'"
        name.startsWith("-") || name.startsWith(".") -> "no puede empezar por '-' ni '.'"
        else -> null
    }

    fun isValid(name: String): Boolean = reject(name) == null
}
