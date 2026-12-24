/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * nombre de equipo del prompt y de Linux. RFC 1123 (una etiqueta): solo `a-z`,
 * `0-9` y `-`, de 1 a 63, sin guion al principio ni al final. Se valida ANTES de guardar o
 * escribir nada: así nunca llega a /etc/hostname, /etc/hosts ni al PS1 nada interpretable
 * (ANSI, `$()`, comillas, saltos de línea).
 */
object HostnameRule {
    const val DEFAULT = "android"
    const val MAX = 63

 /** null si vale; si no, el motivo en una línea (sin repetir el valor recibido). */
    fun reject(name: String): String? = when {
        name.isEmpty() -> "no puede estar vacío"
        name.length > MAX -> "máximo $MAX caracteres"
        name.any { !(it in 'a'..'z' || it in '0'..'9' || it == '-') } -> "solo a-z, 0-9 y '-'"
        name.startsWith("-") || name.endsWith("-") -> "no puede empezar ni acabar en '-'"
        else -> null
    }

    fun isValid(name: String): Boolean = reject(name) == null

 /**
 * la misma regla que `set hostname` y el import de config: recorta bordes
 * y pasa a minúsculas; no sustituye caracteres ni recorta a 63. null si no vale.
 */
    fun normalize(raw: String?): String? {
        val t = raw?.trim()?.lowercase(java.util.Locale.ROOT) ?: return null
        return t.takeIf { isValid(it) }
    }

 /** El valor si, una vez normalizado, vale; si no, [DEFAULT]. */
    fun orDefault(name: String?): String = normalize(name) ?: DEFAULT
}
