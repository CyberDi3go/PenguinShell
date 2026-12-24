/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.settings

/**
 * validación en la UI de `set hostname` (etiqueta RFC 1123) y `set linux idle`.
 * LÓGICA vuelve a validar al guardar; aquí solo se avisa antes y se bloquea el botón.
 */
object HostnameRule {
    const val DEFAULT = org.nivoshell.penguinshell.core.HostnameRule.DEFAULT
    const val MAX = org.nivoshell.penguinshell.core.HostnameRule.MAX
    private val LABEL = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$")

 /** Se pasa a minúsculas (los nombres de equipo no distinguen mayúsculas). */
    fun normalize(raw: String): String = raw.trim().lowercase(java.util.Locale.ROOT)

 /** La regla de LÓGICA (core) más la etiqueta RFC 1123 completa. */
    fun isValid(raw: String): Boolean {
        val h = normalize(raw)
        return org.nivoshell.penguinshell.core.HostnameRule.isValid(h) && LABEL.matches(h)
    }

 /** Mensaje para la UI, o null si es válido. */
    fun message(raw: String): String? {
        val h = normalize(raw)
        return when {
            h.isEmpty() -> "Escribe un nombre de equipo."
            h.length > MAX -> "El nombre de equipo admite hasta 63 caracteres."
            h.startsWith("-") || h.endsWith("-") -> "El nombre de equipo no puede empezar ni acabar en guion."
            !h.all { it in 'a'..'z' || it in '0'..'9' || it == '-' } -> "El nombre de equipo solo admite letras sin tilde, números y guiones."
            !isValid(h) -> "Nombre de equipo no válido."
            else -> null
        }
    }
}

object IdleMinutesRule {
    const val MIN = org.nivoshell.penguinshell.core.IdlePolicy.MIN_MINUTES
    const val MAX = org.nivoshell.penguinshell.core.IdlePolicy.MAX_MINUTES
    const val DEFAULT = org.nivoshell.penguinshell.core.IdlePolicy.DEFAULT_MINUTES

 /** Pasos del botón de Ajustes (cíclico). */
    val STEPS = listOf(1, 2, 5, 10, 15, 30)

    fun isValid(m: Int): Boolean = m in MIN..MAX

 /** Lo que escribe el usuario: número entero de 1 a 30; si no, null. */
    fun parse(raw: String): Int? = org.nivoshell.penguinshell.core.IdlePolicy.parse(raw)

    fun next(current: Int): Int = STEPS.firstOrNull { it > current } ?: STEPS.first()

    fun message(raw: String): String? =
        if (parse(raw) != null) null else "Los minutos deben ser un número entero de $MIN a $MAX."
}
