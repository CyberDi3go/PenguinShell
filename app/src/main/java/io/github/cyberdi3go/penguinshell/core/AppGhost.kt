/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import java.text.Normalizer
import java.util.Locale

/**
 * predicción en gris de una app en la propia línea («w» → «WhatsApp», «ins» → «Instagram»).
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

    private val MARKS = Regex("\\p{Mn}+")

 /** Sin tildes y en minúsculas, SIN recortar (los espacios del final cuentan: «google » → «Google Maps»). */
    internal fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT)

 /** Primera palabra de la línea es una orden real según [isCommand] o un builtin de bash. */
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
 /**
 * la palabra solo es orden por estar en el PATH de la distro. Si lo escrito es el
 * nombre EXACTO de una sola app (sin distinguir mayúsculas), se predice esa app igual.
 */
        isGuestOnly: (String) -> Boolean = { false },
    ): Ghost? {
        if (text.isEmpty() || text[0].isWhitespace() || text.length > 128) return null
        if (!AppMatcher.isPlainName(text)) return null
        if (firstWordIsCommand(text, isCommand)) {
            val first = text.substringBefore(' ').substringBefore('\t')
            if (!isGuestOnly(first)) return null
            val exact = apps.filter { AppMatcher.isExactLabel(text, it.label) }.distinctBy { it.packageName }
            return exact.singleOrNull()?.let { Ghost(it, "") }
        }
        val q = fold(text)
        val cands = apps.mapNotNull { a ->
            val l = fold(a.label)
 // Solo si plegar no cambia la longitud (así el resto se corta en el sitio justo).
            if (l.length != a.label.length || !l.startsWith(q)) null else a
        }
        if (cands.isEmpty()) return null
        val best = cands.sortedWith(
            compareBy<AppMatcher.App>(
                { if (fold(it.label) == q) 0 else 1 },
                { -(usage[it.packageName]?.count ?: 0) },
                { -(usage[it.packageName]?.last ?: 0L) },
                { it.label.length },
                { fold(it.label) },
            ),
        ).first()
        return Ghost(best, best.label.substring(text.length))
    }
}
