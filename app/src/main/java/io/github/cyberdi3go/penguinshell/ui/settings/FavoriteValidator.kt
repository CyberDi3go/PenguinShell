/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.settings

import io.github.cyberdi3go.penguinshell.R

object FavoriteValidator {
    const val MAX_LEN = 48
    const val MAX_COUNT = 12
    private val SAFE = Regex("^[\\p{L}\\p{N} ._+-]+$")

    /** null si es válido; si no, id del texto de error. */
    fun error(value: String, current: List<String>): Int? {
        val v = value.trim()
        return when {
            v.isEmpty() -> R.string.settings_err_empty
            v.length > MAX_LEN -> R.string.fav_err_long
            !SAFE.matches(v) -> R.string.fav_err_chars
            current.any { it.equals(v, ignoreCase = true) } -> R.string.fav_err_dup
            current.size >= MAX_COUNT -> R.string.fav_err_count
            else -> null
        }
    }

    fun move(list: List<String>, index: Int, delta: Int): List<String> {
        val to = index + delta
        if (index !in list.indices || to !in list.indices) return list
        return list.toMutableList().apply { add(to, removeAt(index)) }
    }
}
