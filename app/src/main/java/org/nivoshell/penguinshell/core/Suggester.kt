/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * Sugerencias en vivo mientras se escribe (primera palabra). Lógica pura.
 * Orden: salidas de emergencia > comandos y alias > apps (como «open <nombre>»).
 */
object Suggester {

    fun suggest(
        partial: String,
        commandNames: Collection<String>,
        aliasNames: Collection<String>,
        apps: Collection<AppMatcher.App>,
        limit: Int = 8,
        appOrder: Boolean = false,
        programs: Collection<String> = emptyList(),
    ): List<String> {
        if (partial.isBlank() || limit <= 0) return emptyList()
        val text = partial.trimStart()
 // Con argumentos ya empezados, delegamos en el completado de subcomandos.
        if (text.contains(' ')) {
            val first = text.substringBefore(' ').lowercase()
            val known = first in commandNames || first in aliasNames || first in AppMatcher.EMERGENCY
 // «google m» no es una orden: son letras de un nombre de app con espacios.
            if (!known) {
                if (!AppMatcher.isPlainName(text)) return emptyList()
                return AppMatcher.rank(text, apps, appOrder).take(limit).map { "open ${AppMatcher.quoteArg(it.label)}" }
            }
            return when (val r = CommandCompleter.complete(text, commandNames, aliasNames)) {
                is CompleteResult.Replace -> listOf(r.text.trimEnd())
                is CompleteResult.Candidates -> r.names.take(limit)
                CompleteResult.None -> emptyList()
            }
        }
        val q = AppMatcher.norm(text)
        if (q.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        AppMatcher.EMERGENCY.filter { it.startsWith(q) }.forEach { out += it }
        val cmds = (commandNames + aliasNames).map { it.lowercase() }.distinct()
            .filter { it.startsWith(q) }.sorted()
            // Los programas de Debian van detrás de lo propio y con dos letras: con una serían decenas.
            .let { own -> if (q.length < 2) own else (own + programs.filter { it.startsWith(q) }.sorted()).distinct() }
 // las apps van como «open <nombre>» y siempre les quedan huecos (hasta 3).
        val ranked = if (AppMatcher.isPlainName(text)) AppMatcher.rank(q, apps, appOrder) else emptyList()
        val room = minOf(3, ranked.size, limit)
        cmds.take((limit - out.size - room).coerceAtLeast(0)).forEach { out += it }
        // Dos paquetes pueden compartir etiqueta. Parar al llenar la salida tras deduplicar.
        for (app in ranked) {
            if (out.size >= limit) break
            out += "open ${AppMatcher.quoteArg(app.label)}"
        }
        return out.take(limit)
    }

 /**
 * Predicción en gris tras el cursor (estilo fish/zsh), solo de comandos y alias ([apps] se ignora
 * ): la primera sugerencia que empieza
 * exactamente por lo escrito. Devuelve la línea completa (respetando lo que ya hay) o null.
 * Solo rellena: aceptarla (Tab o gesto →) nunca ejecuta nada sin Intro.
 */
    fun predict(
        partial: String,
        commandNames: Collection<String>,
        aliasNames: Collection<String>,
        apps: Collection<AppMatcher.App>,
        appOrder: Boolean = false,
        programs: Collection<String> = emptyList(),
    ): String? {
        if (partial.isBlank() || partial.endsWith('\n')) return null
        val typed = partial.trimStart().lowercase()
 // Condición QA: lo que ya es una salida no se cambia nunca por otra cosa.
        if (typed.trimEnd() in AppMatcher.EMERGENCY) return null
        val emergency = AppMatcher.EMERGENCY.firstOrNull { it.startsWith(typed) }
        if (emergency != null) return partial + emergency.substring(typed.length)
 // solo comandos y alias; los nombres de apps ya no se predicen en gris.
 // no predecir `fastfetch-android` por encima de `fastfetch` (Linux).
        val s = suggest(partial, commandNames, aliasNames, emptyList(), 32, appOrder, programs)
            .firstOrNull {
                it.length > partial.length && it.startsWith(partial, ignoreCase = true) &&
                    (LineRouter.androidBase(it) == null || partial.contains('-'))
            }
        return if (s != null) partial + s.substring(partial.length) else null
    }
}
