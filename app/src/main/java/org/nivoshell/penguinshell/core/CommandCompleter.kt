/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/** Autocompletado con TAB: comandos, alias y subcomandos. Lógica pura, sin Android. */
object CommandCompleter {

    fun complete(
        partialLine: String,
        commandNames: Collection<String>,
        aliasNames: Collection<String> = emptySet(),
        args: ArgSource = ArgSource.NONE,
    ): CompleteResult {
 // 1.3.0: tras «;», «&&» o «||» se completa la última orden como si fuera la única.
        val sep = lastChainEnd(partialLine)
        if (sep > 0) {
            val head = partialLine.substring(0, sep).trimEnd() + " "
            val tail = partialLine.substring(sep).trimStart()
            if (tail.isEmpty()) return CompleteResult.None
            return when (val r = complete(tail, commandNames, aliasNames, args)) {
                is CompleteResult.Replace -> CompleteResult.Replace(head + r.text)
                is CompleteResult.Candidates -> CompleteResult.Candidates(r.names.map { if (it.contains(' ')) head + it else it })
                else -> r
            }
        }
        val trimmed = partialLine.trimStart()
 // 1.2.7: tras «|» solo se completan los filtros de texto.
        val cut = lastPipe(partialLine)
        if (cut >= 0) {
            val seg = partialLine.substring(cut + 1).trimStart()
            if (seg.contains(' ')) return CompleteResult.None
            val matches = Pipeline.FILTERS.filter { it.startsWith(seg.lowercase()) }
            val head = partialLine.substring(0, cut + 1).trimEnd() + " "
            return when {
                matches.isEmpty() -> CompleteResult.None
                matches.size == 1 -> CompleteResult.Replace(head + matches[0] + " ")
                else -> CompleteResult.Candidates(matches)
            }
        }
        if (trimmed.isEmpty()) {
            return CompleteResult.Candidates(commandNames.distinct().sorted())
        }
        val tokens = Tokenizer.tokenize(trimmed)
        if (tokens.size <= 1 && !partialLine.endsWith(' ')) {
            val prefix = tokens.firstOrNull()?.lowercase() ?: ""
            val matches = (commandNames + aliasNames)
                .filter { it.startsWith(prefix) }.distinct().sorted()
            return when {
                matches.isEmpty() -> CompleteResult.None
                matches.size == 1 -> CompleteResult.Replace(matches[0] + " ")
                else -> {
                    val common = longestCommonPrefix(matches)
                    if (common.length > prefix.length) {
                        CompleteResult.Replace(common)
                    } else {
                        CompleteResult.Candidates(matches)
                    }
                }
            }
        }
        val cmd = tokens[0].lowercase()
 // 1.2.14: nombres de apps (también con espacios) tras open/hide/unhide/shortcuts/...
        appArgument(trimmed, tokens, args)?.let { return it }
        val endsSpace = partialLine.endsWith(' ')
        val words = tokens.drop(1) + if (endsSpace) listOf("") else emptyList()
        if (words.isEmpty()) return CompleteResult.None
        val prefix = words.last().lowercase()
        val pool = when (words.size) {
            1 -> subcommands(cmd, commandNames) + extraSubcommands(cmd, args)
            2 -> secondArgument(cmd, words[0].lowercase())
            else -> emptyList()
        }.distinct()
        // Theme IDs come from the finite built-in catalog, independent of how many apps are installed.
        if (pool.isEmpty() || (cmd != "theme" && prefix.isEmpty() && words.size == 1 && pool.size > MAX_EMPTY_LIST)) return CompleteResult.None
        val matches = pool.filter { it.startsWith(prefix) }
        val head = if (endsSpace) partialLine.trimStart() else trimmed.dropLast(words.last().length)
        return when {
            matches.isEmpty() -> CompleteResult.None
            matches.size == 1 -> CompleteResult.Replace(head + matches[0] + " ")
            else -> {
                val common = longestCommonPrefix(matches)
                if (common.length > prefix.length) CompleteResult.Replace(head + common) else CompleteResult.Candidates(matches)
            }
        }
    }

 /** Datos del teléfono para completar argumentos (etiquetas de apps, apps ocultas, grupos). */
    class ArgSource(
        val apps: () -> List<String> = { emptyList() },
        val hidden: () -> List<String> = { emptyList() },
        val tags: () -> List<String> = { emptyList() },
    ) {
        companion object { val NONE = ArgSource() }
    }

 /** Órdenes cuyo argumento es una app (posición del primer argumento de app). */
    private val APP_ARG = mapOf(
        "open" to 1, "launch" to 1, "uninstall" to 1, "hide" to 1, "unhide" to 1,
        "shortcuts" to 1, "sc" to 1, "fav" to 2, "favs" to 2, "tag" to 3, "tags" to 3,
    )

    private fun appArgument(trimmed: String, tokens: List<String>, args: ArgSource): CompleteResult? {
        val cmd = tokens[0].lowercase()
        val pos = APP_ARG[cmd] ?: return null
        if (pos == 2 && tokens.getOrNull(1)?.lowercase() != "add") return null
        if (pos == 3 && tokens.getOrNull(2)?.lowercase() !in setOf("add", "rm", "del")) return null
        if (tokens.size < pos + 1) return null
 // Texto tras las palabras fijas: la etiqueta puede tener espacios.
        var rest = trimmed
        repeat(pos) { rest = rest.trimStart().drop(tokens[it].length) }
        rest = rest.trimStart()
        if (rest.isEmpty() || rest.length > 64 || rest.contains('"') || rest.contains('\'')) return null
        val head = trimmed.dropLast(rest.length)
        val labels = (if (cmd == "unhide") args.hidden() else args.apps()).distinct()
 // misma normalización que AppMatcher (sin tildes, mayúsculas ni signos).
        val q = AppMatcher.compact(rest)
        if (q.isEmpty()) return null
        val matches = labels.filter { AppMatcher.compact(it).startsWith(q) }.sortedBy { it.lowercase() }
        return when {
            matches.isEmpty() -> CompleteResult.None
            matches.size == 1 -> CompleteResult.Replace(head + matches[0] + " ")
            else -> {
                val common = longestCommonPrefixIgnoreCase(matches)
                if (common.length > rest.length) CompleteResult.Replace(head + common)
                else CompleteResult.Candidates(matches.take(MAX_APP_CANDIDATES).map { head + it })
            }
        }
    }

    private fun extraSubcommands(cmd: String, args: ArgSource): List<String> = when (cmd) {
        "tag", "tags" -> args.tags().sorted()
        "wifi" -> listOf("internet")
        "volume", "vol" -> listOf("panel")
        else -> emptyList()
    }

 /** Tercera palabra: valores de `set`, destino de `config export`, acción de `tag`. */
    internal fun secondArgument(cmd: String, first: String): List<String> = when (cmd) {
        "set" -> org.nivoshell.penguinshell.data.ConfigSchema.KEYS.firstOrNull { it.name == first }
            ?.let { values(it.allowed) }.orEmpty()
        "config" -> when (first) {
            "export" -> listOf("clip", "file")
            "import" -> listOf("clip")
            else -> emptyList()
        }
        "tag", "tags" -> listOf("add", "rm", "del")
        else -> emptyList()
    }

 /** Valores cerrados de una clave («on|off»); los rangos numéricos («10-28») no se listan. */
    internal fun values(allowed: String): List<String> {
        val v = allowed.split('|').map { it.trim() }
            .filter { it.isNotEmpty() && !it.contains(' ') && !RANGE.matches(it) && !it.contains('<') }
        return if (v.isEmpty()) emptyList() else v + "default"
    }

    private val RANGE = Regex("^-?\\d+(\\.\\d+)?-\\d+(\\.\\d+)?$")
    private const val MAX_EMPTY_LIST = 40
    private const val MAX_APP_CANDIDATES = 12

    fun longestCommonPrefixIgnoreCase(items: List<String>): String {
        if (items.isEmpty()) return ""
        var n = items[0].length
        for (s in items) {
            var i = 0
            while (i < n && i < s.length && s[i].lowercaseChar() == items[0][i].lowercaseChar()) i++
            n = i
        }
        return items[0].take(n)
    }

 /** Índice justo tras el último «;», «&&» o «||» fuera de comillas, o -1. */
    internal fun lastChainEnd(line: String): Int {
        var quote: Char? = null
        var last = -1
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\\' -> i++
                quote != null -> if (c == quote) quote = null
                c == '"' || c == '\'' -> quote = c
                c == ';' -> last = i + 1
                (c == '&' || c == '|') && line.getOrNull(i + 1) == c -> { last = i + 2; i++ }
            }
            i++
        }
        return last
    }

 /** Posición del último «|» real (fuera de comillas), o -1. */
    internal fun lastPipe(line: String): Int {
        var quote: Char? = null
        var last = -1
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\\' -> i++
                quote != null -> if (c == quote) quote = null
                c == '"' || c == '\'' -> quote = c
                c == '|' -> last = i
            }
            i++
        }
        return last
    }

    fun subcommands(cmd: String, commandNames: Collection<String>): List<String> = when (cmd) {
        "stopwatch", "sw" -> listOf("start", "stop", "lap", "reset")
        "rand" -> listOf("coin")
        "theme" -> org.nivoshell.penguinshell.data.SettingsStoreImpl.THEMES.toList()
        "man", "help" -> (commandNames + ManualTexts.TOPICS).distinct().sorted()
        "set" -> org.nivoshell.penguinshell.data.ConfigSchema.KEYS.map { it.name }
        "font" -> listOf("default")
        "history" -> listOf("clear")
        "pipes", "pipes.sh" -> listOf("-p", "-t")
        "cbonsai", "bonsai" -> listOf("-l", "-i", "-b")
        "tty-clock", "clock" -> listOf("-C")
        "config" -> listOf("show", "export", "import", "reset", "apply")
        "torch", "flash" -> listOf("on", "off")
        "volume", "vol" -> listOf("up", "down", "mute")
        "notes", "note" -> listOf("add", "rm", "clear")
        "todo" -> listOf("add", "done", "undo", "rm", "clear")
        "fav", "favs" -> listOf("add", "rm")
        "red", "net" -> listOf("ping", "dns", "puertos", "cert", "web", "subred", "encender", "ip", "ayuda")
        "servidores", "srv", "servers" -> listOf("lista", "estado", "añadir", "borrar")
        "tab" -> listOf("new", "list", "next", "close")
        "linux" -> listOf("install", "setup", "limits", "reset", "remove", "log", "red", "passwd", "legacy")
        "uninstall", "open" -> emptyList()
        "settings" -> listOf("wifi", "bluetooth", "display", "sound", "apps", "battery", "home", "about", "date", "security", "storage", "locale", "nfc", "airplane", "appinfo")
        else -> emptyList()
    }

    fun longestCommonPrefix(items: List<String>): String {
        if (items.isEmpty()) return ""
        var prefix = items[0]
        for (i in 1 until items.size) {
            while (!items[i].startsWith(prefix)) {
                prefix = prefix.dropLast(1)
                if (prefix.isEmpty()) return ""
            }
        }
        return prefix
    }
}
