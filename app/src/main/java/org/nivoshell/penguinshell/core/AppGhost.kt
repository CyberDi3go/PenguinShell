/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * Predicción en gris de una app en la propia línea («w» → «WhatsApp», «ins» → «Instagram»).
 * Lógica pura. Solo por inicio de la etiqueta (sin tildes ni mayúsculas); a igualdad, primero la
 * más usada, luego la más reciente, luego la más corta y por orden alfabético. Lo que ya es una
 * orden real (del launcher, de Linux o de bash) nunca se predice como app: `ls` ejecuta ls.
 */
object AppGhost {

    /** [suffix] = lo que falta tras lo escrito (vacío si ya está entero); [app] = la que abre Intro. */
    data class Ghost(val app: AppMatcher.App, val suffix: String)

    /** Órdenes internas de bash: nunca se toman por nombres de app. */
    val BASH_BUILTINS = setOf(
        "alias", "bg", "bind", "break", "builtin", "caller", "cd", "command", "compgen", "complete",
        "continue", "declare", "dirs", "disown", "echo", "enable", "eval", "exec", "exit", "export",
        "false", "fc", "fg", "getopts", "hash", "help", "history", "jobs", "kill", "let", "local",
        "logout", "mapfile", "popd", "printf", "pushd", "pwd", "read", "readonly", "return", "set",
        "shift", "shopt", "source", "suspend", "test", "time", "times", "trap", "true", "type",
        "typeset", "ulimit", "umask", "unalias", "unset", "wait",
    )

    internal fun fold(s: String): String = AppMatcher.fold(s)

    /** La primera palabra puede ser una orden del launcher, un builtin o un ejecutable. */
    fun firstWordIsCommand(text: String, isCommand: (String) -> Boolean): Boolean {
        val first = text.trimStart().substringBefore(' ').substringBefore('\t')
        if (first.isEmpty()) return false
        return first in BASH_BUILTINS || isCommand(first) || (first != first.lowercase() && isCommand(first.lowercase()))
    }

    fun predict(
        text: String,
        apps: Collection<AppMatcher.App>,
        usage: Map<String, AppPrefs.Usage>,
        isCommand: (String) -> Boolean,
        // Solo una app exacta y única puede coincidir con una orden exclusiva del PATH.
        isGuestOnly: (String) -> Boolean = { false },
    ): Ghost? {
        if (text.isEmpty() || text[0].isWhitespace() || text.length > 128) return null
        if (!AppMatcher.isPlainName(text)) return null
        if (firstWordIsCommand(text, isCommand)) {
            val first = text.substringBefore(' ').substringBefore('\t')
            if (!isGuestOnly(first)) return null
            return AppMatcher.uniqueExact(text, apps)?.let { Ghost(it, "") }
        }

        val q = fold(text)
        // minWithOrNull conserva el primer empate igual que una ordenación estable.
        // Basta con recordar al ganador durante el recorrido del catálogo.
        val order = compareBy<AppMatcher.App>(
            { if (it.folded == q) 0 else 1 },
            { -(usage[it.packageName]?.count ?: 0) },
            { -(usage[it.packageName]?.last ?: 0L) },
            { it.label.length },
            { it.folded },
        )
        val best = apps.asSequence().filter {
            // El sufijo debe empezar en el mismo índice UTF-16 que en el nombre original.
            it.folded.length == it.label.length && it.folded.startsWith(q)
        }.minWithOrNull(order) ?: return null
        // Un acento combinante puede ocupar una unidad adicional en la entrada.
        if (text.length > best.label.length) return null
        return Ghost(best, best.label.substring(text.length))
    }
}
