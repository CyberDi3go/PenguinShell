/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import android.view.HapticFeedbackConstants

/**
 * política de la vibración breve (`set haptic on|off`, activada por defecto).
 * Solo decide QUÉ constante de [HapticFeedbackConstants], CUÁNDO y con qué pausa; la UI la ejecuta con
 * `View.performHapticFeedback(constante)` SIN flags de forzado, así que se respeta el ajuste del
 * sistema («Vibración al tocar») y no hace falta el permiso VIBRATE.
 */
object HapticPolicy {
    enum class Kind {
 /** Un paso por el historial (↑ o ↓). */
        HistoryStep,
 /** Tope del historial: no hay más arriba o abajo. */
        HistoryEdge,
 /** Se ejecuta una orden (Intro o toque). */
        Execute,
    }

 /** Un toque háptico: [constant] tras [delayMs]. */
    data class Pulse(val constant: Int, val delayMs: Long = 0L)

 /** CONFIRM y REJECT son de la API 30. */
    const val API_CONFIRM_REJECT = 30

 // CONFIRM y REJECT (API 30) solo se devuelven con sdk >= 30; en la 29 se usan CONTEXT_CLICK y CLOCK_TICK.
    @android.annotation.SuppressLint("InlinedApi")
    fun pulses(kind: Kind, enabled: Boolean, sdk: Int): List<Pulse> {
        if (!enabled) return emptyList()
        return when (kind) {
 // minSdk 29: CLOCK_TICK (API 21) existe siempre.
            Kind.HistoryStep -> listOf(Pulse(HapticFeedbackConstants.CLOCK_TICK))
            Kind.Execute ->
                if (sdk >= API_CONFIRM_REJECT) listOf(Pulse(HapticFeedbackConstants.CONFIRM))
                else listOf(Pulse(HapticFeedbackConstants.CONTEXT_CLICK))
            Kind.HistoryEdge ->
                if (sdk >= API_CONFIRM_REJECT) listOf(Pulse(HapticFeedbackConstants.REJECT))
                else listOf(Pulse(HapticFeedbackConstants.CLOCK_TICK), Pulse(HapticFeedbackConstants.CLOCK_TICK, 70L))
        }
    }

 /**
 * ↑ ([up] = true) o ↓ con el cursor del historial en [oldIndex] (-1 = línea en curso) y [size] entradas.
 * Es tope si la pulsación no mueve nada: ↑ sin historial o ya en la entrada más antigua, ↓ sin haber subido.
 */
    fun historyKind(up: Boolean, oldIndex: Int, size: Int): Kind = when {
        up && (size == 0 || oldIndex == 0) -> Kind.HistoryEdge
        !up && oldIndex == -1 -> Kind.HistoryEdge
        else -> Kind.HistoryStep
    }

 /**
 * el tope del historial vibra UNA vez; mantener la flecha (o repetir el gesto) en el tope no
 * repite el aviso hasta que el cursor se mueva.
 */
    class EdgeGate {
        private var latched = false
        fun pass(kind: Kind): Boolean = when (kind) {
            Kind.HistoryEdge -> if (latched) false else { latched = true; true }
            Kind.HistoryStep -> { latched = false; true }
            Kind.Execute -> true
        }
        fun reset() { latched = false }
    }
}

/**
 * `haptic` pasa a estar activado por defecto. Quien lo tenía en off solo por el valor antiguo
 * (que se guardaba tal cual en el archivo) no se distingue de quien lo apagó a mano, así que la
 * migración se hace UNA vez (marca en las preferencias): el valor guardado pasa a on. Desde entonces
 * se respeta lo que elija el usuario.
 */
object HapticMigration {
 /** @return (valor final, hay que guardar la marca de migración hecha). */
    fun apply(stored: Boolean, alreadyMigrated: Boolean): Pair<Boolean, Boolean> =
        if (alreadyMigrated) stored to false else true to true
}
