/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * Qué órdenes cambian algo (ajustes, datos, el móvil). Ninguna se ejecuta por un gesto
 * ni por tocar una sugerencia: siempre hace falta Intro. Lógica pura.
 */
object MutatingCommands {
    /** Siempre cambian algo si llevan argumentos (o siempre, si están en [ALWAYS]). */
    private val WITH_ARGS = setOf(
        "set", "export", "alias", "theme", "font", "username", "user", "hostname",
        "volume", "vol", "brightness", "notify", "remind",
        // 1.2.13: ocultar y mostrar apps.
        "hide", "unhide",
        // El portapapeles: con texto lo cambia (salvo «clip get»).
        "clip", "clipboard", "pbcopy", "copy", "yank",
    )
    private val ALWAYS = setOf("unalias", "unset", "uninstall", "backup", "restore", "import", "torch")

    /** Subórdenes que cambian algo, por comando. */
    private val SUBCOMMANDS = mapOf(
        "config" to setOf("import", "apply", "reset"),
        "history" to setOf("-c"),
        "notes" to setOf("add", "rm", "del", "clear"),
        "note" to setOf("add", "rm", "del", "clear"),
        "todo" to setOf("add", "done", "undo", "rm", "del", "clear"),
        "fav" to setOf("add", "rm", "del"),
        "favs" to setOf("add", "rm", "del"),
    )
    /** Con argumentos libres que no son ls/list, también guardan (p. ej. «notes texto»). */
    private val FREE_TEXT_SAVES = setOf("notes", "note")

    private val CLIP = setOf("clip", "clipboard", "pbcopy", "copy", "yank")

    /** Nombres para la documentación y los tests. */
    /** 1.2.10: `tag <grupo> add|rm|del` (la suborden va en segundo lugar). */
    private val TAG = setOf("tag", "tags")
    private val TAG_SUBS = setOf("add", "rm", "remove", "del", "delete")

    val NAMES: Set<String> get() = WITH_ARGS + ALWAYS + SUBCOMMANDS.keys + TAG

    /**
     * true si la línea cambia algo. Sigue los alias con [resolveAlias] (como LineParser),
     * así que un alias a una orden que cambia algo también cuenta como tal.
     */
    fun isMutating(
        line: String,
        isBuiltin: (String) -> Boolean = { false },
        resolveAlias: (String) -> String? = { null },
    ): Boolean {
        val parsed = LineParser.parse(line.trim(), isBuiltin, resolveAlias)
        val ok = parsed as? LineParser.Result.Ok ?: return parsed is LineParser.Result.Fail
        return isMutating(ok.name.lowercase(), ok.args)
    }

    fun isMutating(name: String, args: List<String>): Boolean {
        val first = args.firstOrNull()?.lowercase()
        return when {
            name in ALWAYS -> true
            name in TAG -> args.getOrNull(1)?.lowercase() in TAG_SUBS
            name in WITH_ARGS -> args.isNotEmpty() && !(name in CLIP && first == "get")
            name in SUBCOMMANDS -> {
                if (first == null) false
                else first in SUBCOMMANDS.getValue(name) ||
                    (name in FREE_TEXT_SAVES && first !in setOf("ls", "list"))
            }
            else -> false
        }
    }
}
