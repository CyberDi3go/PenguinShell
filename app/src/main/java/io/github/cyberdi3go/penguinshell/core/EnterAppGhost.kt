/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * al pulsar Intro, no se recalcula la predicción en gris ni se pide la lista de apps
 * en el hilo principal. Si hay un ghost ya calculado para esta línea, se usa; si la caché
 * caducó o aún no llegó, se resuelve fuera del hilo principal.
 */
object EnterAppGhost {
    sealed class Action {
        data class UseCached(val ghost: AppGhost.Ghost) : Action()
        data object ResolveOffMain : Action()
        data object Skip : Action()
    }

 /**
 * [accepted] = app aceptada con Tab/deslizar: Intro la abre aunque [mayBeApp] sea
 * false (LINUX_COMMON, builtin, caracteres que el router veta), mientras el texto no se haya editado.
 */
    fun decide(
        line: String,
        cachedFor: String?,
        cached: AppGhost.Ghost?,
        mayBeApp: Boolean,
        accepted: AcceptSuggestion.Mark? = null,
    ): Action = when {
        AcceptSuggestion.holds(accepted, line) -> Action.UseCached(accepted!!.ghost)
        cached != null && cachedFor == line -> Action.UseCached(cached)
        mayBeApp -> Action.ResolveOffMain
        else -> Action.Skip
    }

 /** ¿Podría ser una app predicha? Solo comprobaciones baratas, sin lista de apps. */
    fun mayBeApp(text: String, isCommand: (String) -> Boolean): Boolean =
        text.isNotBlank() && AppMatcher.isPlainName(text) && !AppGhost.firstWordIsCommand(text, isCommand)
}
