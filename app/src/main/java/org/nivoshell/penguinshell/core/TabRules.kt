/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * pestañas. La pestaña 1 es la terminal de siempre (launcher + Debian, sin cambios); las demás
 * son terminales Debian independientes (su proot, pty, bash, scrollback e historial). Índices desde 0.
 */
object TabRules {
    const val MAX = 8
 /** Segunda pulsación de «×» (con un programa en marcha) dentro de este tiempo: cierra. */
    const val CLOSE_CONFIRM_MS = 3_000L
 /** Líneas de scrollback por pestaña. */
    const val SCROLLBACK = 3_000
    const val ANIM_MS = 180

    sealed interface Cmd {
        data object New : Cmd
        data object List : Cmd
        data object Next : Cmd
 /** [n] desde 1; null = la actual. */
        data class Close(val n: Int?) : Cmd
        data class Go(val n: Int) : Cmd
        data class Bad(val message: String) : Cmd
    }

    const val USAGE = "tab [new|close [n]|list|next|<n>]"

    fun parse(args: List<String>): Cmd {
        val a = args.map { it.lowercase() }
        return when {
            a.isEmpty() || a == listOf("list") || a == listOf("ls") -> Cmd.List
            a == listOf("new") || a == listOf("+") -> Cmd.New
            a == listOf("next") -> Cmd.Next
            a == listOf("close") || a == listOf("x") -> Cmd.Close(null)
            a.size == 2 && a[0] == "close" -> a[1].toIntOrNull()?.takeIf { it in 1..MAX }?.let { Cmd.Close(it) } ?: Cmd.Bad("tab: no existe la pestaña '${a[1].take(8)}'")
            a.size == 1 && a[0].toIntOrNull() != null -> a[0].toInt().takeIf { it in 1..MAX }?.let { Cmd.Go(it) } ?: Cmd.Bad("tab: no existe la pestaña '${a[0].take(8)}'")
            else -> Cmd.Bad("tab: uso: $USAGE")
        }
    }

 /** «n/N» solo con más de una pestaña. */
    fun indicator(current: Int, total: Int): String? = if (total > 1) "${current + 1}/$total" else null

 /** «×» solo en una pestaña extra (la 1 es la terminal principal y no se cierra). */
    fun showClose(current: Int, total: Int): Boolean = total > 1 && current > 0

    fun canAdd(total: Int): Boolean = total < MAX

    fun next(current: Int, total: Int): Int = if (total <= 1) 0 else (current + 1) % total

 /** Pestaña que queda activa tras cerrar [closed] (con [totalBefore] pestañas antes de cerrar). */
    fun afterClose(current: Int, closed: Int, totalBefore: Int): Int {
        val total = totalBefore - 1
        if (total <= 1) return 0
        return when {
            current > closed -> current - 1
            current == closed -> (closed - 1).coerceIn(0, total - 1)
            else -> current
        }
    }

 /** Número libre (2..) para el historial `~/.bash_history_tab<n>` de una pestaña nueva. */
    fun freeSlot(used: Set<Int>): Int = (2..MAX + 1).first { it !in used }

 /**
 * ¿Hay un programa en marcha en la pestaña? Heurística barata sobre la fila del cursor: el prompt de
 * bash termina en `$ ` o `# ` con el cursor justo detrás. Si no, se pide confirmación al cerrar.
 */
    fun looksIdle(cursorRowText: String, cursorCol: Int): Boolean {
        val t = cursorRowText.trimEnd()
        if (t.isEmpty()) return false
        return (t.endsWith("$") || t.endsWith("#")) && cursorCol >= t.length
    }
}
