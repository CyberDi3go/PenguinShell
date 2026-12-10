/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * deslizar a la derecha o Tab con una predicción de app SOLO rellena el nombre exacto
 * (`WhatsApp`, `PS App`), nunca `open`. Intro abre esa app. Si el router no la tomaría (choca con
 * [LineRouter.LINUX_COMMON], un builtin de bash o caracteres vetados), una [Mark] interna recuerda
 * la app aceptada mientras el usuario no edite la línea. Nada se ejecuta sin Intro.
 *
 * la marca solo sobrevive al relleno que la creó. Cualquier otro cambio de la
 * línea la borra — historial, pegar, `setInput` externo, limpiar o deslizar a la izquierda —
 * también si el texto nuevo coincide con el de la marca (p. ej. el historial vuelve a dejar `nano`).
 * [holds] compara siempre con el texto actual de la línea (`input.text`).
 */
object AcceptSuggestion {
    data class Mark(val line: String, val ghost: AppGhost.Ghost)

    fun mark(ghost: AppGhost.Ghost): Mark =
        Mark(line = ghost.app.label, ghost = ghost.copy(suffix = ""))

 /** Texto que queda en la línea: el nombre exacto de la app, nunca el prefijo `open`. */
    fun appLine(ghost: AppGhost.Ghost): String = mark(ghost).line

 /** ¿La [mark] sigue válida para el texto actual de la línea ([current], p. ej. `input.text`)? */
    fun holds(mark: Mark?, current: String): Boolean = mark != null && current == mark.line

 /**
 * La marca solo se conserva si [fromAcceptFill] es el relleno Tab/deslizar que la creó y
 * [newText] es el texto actual de la línea. Cualquier otra reescritura la tira.
 */
    fun retain(mark: Mark?, newText: String, fromAcceptFill: Boolean): Mark? =
        if (fromAcceptFill && holds(mark, newText)) mark else null
}
