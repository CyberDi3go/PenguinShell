/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * Mapa de gestos de la 1.1.0 (PLAN.md §21). Lógica pura que la UI consulta:
 * cada gesto tiene su orden o su tecla equivalente, y ninguno ejecuta sin Intro
 * una orden que cambie algo.
 */
object GestureMap {

    enum class Zone { INPUT, BACKGROUND, OUTPUT, ANY, CORNER }

 /** Lo que la UI hace al reconocer el gesto. */
    enum class Action {
 /** Aceptar la sugerencia (= TAB). */
        COMPLETE,
 /** Borrar la última palabra; con la línea vacía, nada (= Ctrl+W). */
        DELETE_WORD,
 /** deslizar ← borra TODA la línea de órdenes. */
        CLEAR_LINE,
        HISTORY_PREV,
        HISTORY_NEXT,
 /** Abrir la paleta (= `palette`). */
        OPEN_PALETTE,
 /** Limpiar la pantalla (= `clear`, Ctrl+L). */
        CLEAR,
 /** Gesto reservado, sin efecto. */
        NONE,
 /** Pellizco: tamaño de letra en vivo (= `set font <n>`). */
        FONT_ZOOM,
 /** Selector de launcher: EmergencyExit.openHomeChooser directo, sin pasar por el motor. */
        PANIC,
 /** Pulsación larga sobre la línea de entrada: seleccionar texto (sistema). */
        SELECT_TEXT,
 /** mantener pulsada una línea de salida: copiarla. */
        COPY_LINE,
 /** mantener pulsada la línea de órdenes: pegar (solo inserta). */
        PASTE,
 /** doble toque en la salida: al final y a seguirlo. */
        JUMP_END,
    }

    enum class Gesture(
        val zone: Zone,
        val action: Action,
 /** Orden equivalente registrada (primer token), o null si el equivalente es una tecla. */
        val command: String?,
 /** Tecla equivalente para teclado físico / TalkBack, o null. */
        val key: String?,
 /** Texto corto para `help gestos` y la acción de TalkBack. */
        val label: String,
 /** El gesto ejecuta una orden sin Intro (solo se permite si esa orden no cambia nada). */
        val runsWithoutEnter: Boolean,
 /** Cambia algo persistente. */
        val mutates: Boolean = false,
    ) {
        SWIPE_RIGHT_INPUT(Zone.INPUT, Action.COMPLETE, null, "TAB", "desliza → en cualquier sitio: completar (Tab)", false),
        SWIPE_LEFT_INPUT(Zone.INPUT, Action.CLEAR_LINE, null, null, "desliza ← en cualquier sitio: borrar la línea", false),
        SWIPE_UP_INPUT(Zone.INPUT, Action.HISTORY_PREV, "history", "↑", "desliza ↑ en la línea: orden anterior", false),
        SWIPE_DOWN_INPUT(Zone.INPUT, Action.HISTORY_NEXT, "history", "↓", "desliza ↓ en la línea: orden siguiente", false),
        LONG_PRESS_BACKGROUND(Zone.BACKGROUND, Action.OPEN_PALETTE, "palette", null, "mantén 2 dedos: ajustes y paleta (o escribe settings)", true),
        DOUBLE_TAP_BACKGROUND(Zone.OUTPUT, Action.JUMP_END, null, null, "doble toque en la salida: ir al final y seguirla", false),
        LONG_PRESS_OUTPUT(Zone.OUTPUT, Action.COPY_LINE, null, null, "mantén una línea de la salida: copiarla", false),
 // No ejecuta ninguna orden: cambia la letra en vivo y la UI la guarda (se deshace con `set font default`).
        PINCH_OUTPUT(Zone.OUTPUT, Action.FONT_ZOOM, "set", null, "pellizco en la salida: tamaño de letra (set font <n>)", false, mutates = true),
        THREE_FINGER_HOLD(Zone.ANY, Action.PANIC, "home", null, "3 dedos quietos 0,8 s: salir a otro launcher", true),
        CORNER_HOLD(Zone.CORNER, Action.PANIC, "home", null, "mantén la esquina superior derecha 1,5 s: salir", true),
        LONG_PRESS_INPUT(Zone.INPUT, Action.PASTE, null, null, "mantén la línea de órdenes: pegar (nunca ejecuta)", false),
    }

    const val PANIC_THREE_FINGER_MS = 800L
    const val PANIC_CORNER_MS = 1500L
    const val PANIC_CORNER_DP = 48
 /** La paleta espera esto por si llega otro dedo (gana el pánico). */
    const val PALETTE_DELAY_MS = 150L

 /** Órdenes del pánico, siempre por delante de cualquier app. */
    val PANIC_COMMANDS = listOf("exit", "home", "android")

 /** Leyenda del primer arranque (dos líneas tenues, una sola vez; `help gestos` la repite). */
    val LEGEND = listOf(
        "desliza → completar · ← borrar la línea · ↑↓ historial · 2 dedos quietos: paleta y ajustes",
        "salir: 3 dedos quietos o exit · ajustes: settings",
        "help start: primeros pasos · help gestures: todos los gestos",
    )

 /** Pista tenue en la línea vacía (se apaga con `set hint off`). */
    const val EMPTY_LINE_HINT = "" // 1.1.0: la línea vacía solo muestra prompt y cursor

    fun forAction(action: Action): List<Gesture> = Gesture.values().filter { it.action == action }

 // --- Toque en una sugerencia ---

    sealed class Tap {
 /** Solo escribir la línea; se ejecuta con Intro. */
        data class Fill(val line: String) : Tap()
 /** Ejecutar ya (solo `open <app>`). */
        data class Run(val line: String) : Tap()
    }

 /**
 * Qué hacer al tocar una sugerencia: las apps (`open <nombre>`) se abren directamente;
 * cualquier otra orden solo se escribe en la línea. Nada que cambie algo se ejecuta sin Intro.
 */
    fun onSuggestionTap(
        suggestion: String,
        isBuiltin: (String) -> Boolean = { false },
        resolveAlias: (String) -> String? = { null },
    ): Tap {
        val s = suggestion.trim()
        val t = Tokenizer.parse(s)
        val isOpenApp = !t.unclosedQuote && t.tokens.size >= 2 &&
            t.tokens[0] == "open" && t.tokens.drop(1).joinToString(" ").isNotBlank()
        return if (isOpenApp && !MutatingCommands.isMutating(s, isBuiltin, resolveAlias)) Tap.Run(s)
        else Tap.Fill(s)
    }
}
