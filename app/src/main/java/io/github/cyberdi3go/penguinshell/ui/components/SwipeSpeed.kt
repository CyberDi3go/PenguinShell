/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.components

import kotlin.math.abs

/**
 * velocidad de los gestos verticales (historial arriba/abajo).
 * [firstDp] = recorrido para el primer paso; [repeatDp] = recorrido para cada paso más sin soltar;
 * [minIntervalMs] = tiempo mínimo entre pasos repetidos; [damping] = fracción del movimiento que
 * cuenta tras el primer paso (amortiguación). `fast` equivale a lo que había 
 */
enum class SwipeSpeed(val id: String, val label: String, val firstDp: Float, val repeatDp: Float, val minIntervalMs: Long, val damping: Float) {
    SLOW("slow", "Slow", 56f, 80f, 260L, 0.6f),
    NORMAL("normal", "Normal", 44f, 60f, 170L, 0.8f),
    FAST("fast", "Fast", 32f, 32f, 0L, 1f),
    ;

    fun next(): SwipeSpeed = entries[(ordinal + 1) % entries.size]

    companion object {
        val DEFAULT = NORMAL
        fun fromId(id: String?): SwipeSpeed = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * curva de pasos de un gesto vertical. Lógica pura (JVM).
 * Devuelve -1 (arriba: anterior), +1 (abajo: siguiente) o 0 por cada movimiento.
 * El primer paso necesita [firstPx]; los siguientes, [repeatPx] de recorrido amortiguado y
 * [minIntervalMs] desde el anterior. Cambiar de sentido cuenta desde cero.
 */
class VerticalStepCurve(
    val firstPx: Float,
    private val repeatPx: Float,
    private val minIntervalMs: Long,
    private val damping: Float,
) {
    private var acc = 0f
    private var steps = 0
    private var lastMs = 0L

    val stepCount: Int get() = steps

 /** El primer paso ya lo dio quien clasificó el gesto (p. ej. al fijar el eje vertical). */
    fun primed(nowMs: Long, dir: Int) {
        acc = 0f
        steps = 1
        lastMs = nowMs
        lastDir = dir
    }

    private var lastDir = 0

    fun onMove(dy: Float, nowMs: Long): Int {
        val d = if (steps == 0) dy else dy * damping
        if (acc != 0f && (acc < 0f) != (d < 0f) && d != 0f) acc = 0f // cambio de sentido
        acc += d
        val need = if (steps == 0) firstPx else repeatPx
        if (abs(acc) < need) return 0
        val dir = if (acc < 0f) -1 else 1
        if (steps > 0 && dir == lastDir && nowMs - lastMs < minIntervalMs) {
            acc = if (acc < 0f) -need else need // espera sin acumular de más
            return 0
        }
        acc = 0f
        steps++
        lastMs = nowMs
        lastDir = dir
        return dir
    }

    companion object {
        fun of(speed: SwipeSpeed, density: Float): VerticalStepCurve =
            VerticalStepCurve(speed.firstDp * density, speed.repeatDp * density, speed.minIntervalMs, speed.damping)
    }
}
