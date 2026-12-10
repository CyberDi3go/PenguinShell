/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.AliasRules
import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

/** Convierte «3» (1-based, como ve el usuario) en índice 0-based. */
private fun idx(s: String?): Int? = s?.toIntOrNull()?.minus(1)

class NotesCommand : Command {
    override val name = "notes"
    override val aliases = listOf("note")
    override val summary = "Quick local notes stored on device"
    override val usage = "notes [add <text>|rm <n>|clear]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val s = ctx.store
        return when (args.firstOrNull()) {
            null, "ls", "list" -> {
                val n = s.notes()
                if (n.isEmpty()) CommandResult.info("(no notes) Usage: notes add <text>")
                else CommandResult.ok(*n.mapIndexed { i, t -> "%3d  %s".format(i + 1, t) }.toTypedArray())
            }
            "add" -> {
                val t = args.drop(1).joinToString(" ")
                if (t.isBlank()) CommandResult.error("Usage: notes add <text>")
                else { s.addNote(t); CommandResult.info("Note saved (${s.notes().size}).") }
            }
            "rm", "del" -> if (s.removeNote(idx(args.getOrNull(1)) ?: -1)) CommandResult.info("Note deleted.")
                else CommandResult.error("Note not found.")
            "clear" -> { s.clearNotes(); CommandResult.info("Notes cleared.") }
            else -> { s.addNote(args.joinToString(" ")); CommandResult.info("Note saved.") }
        }
    }
}

class TodoCommand : Command {
    override val name = "todo"
    override val summary = "To-do list"
    override val usage = "todo [add <text>|done <n>|undo <n>|rm <n>|clear [done]]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val s = ctx.store
        return when (args.firstOrNull()) {
            null, "ls", "list" -> {
                val t = s.todos()
                if (t.isEmpty()) CommandResult.info("(no tasks) Usage: todo add <text>")
                else CommandResult.ok(*t.mapIndexed { i, x -> "%3d  [%s] %s".format(i + 1, if (x.done) "x" else " ", x.text) }.toTypedArray())
            }
            "add" -> {
                val t = args.drop(1).joinToString(" ")
                if (t.isBlank()) CommandResult.error("Usage: todo add <text>")
                else { s.addTodo(t); CommandResult.info("Task added (${s.todos().size}).") }
            }
            "done" -> if (s.setTodoDone(idx(args.getOrNull(1)) ?: -1, true)) CommandResult.info("Done.")
                else CommandResult.error("Task not found.")
            "undo" -> if (s.setTodoDone(idx(args.getOrNull(1)) ?: -1, false)) CommandResult.info("Marked pending.")
                else CommandResult.error("Task not found.")
            "rm", "del" -> if (s.removeTodo(idx(args.getOrNull(1)) ?: -1)) CommandResult.info("Task deleted.")
                else CommandResult.error("Task not found.")
            "clear" -> { s.clearTodos(onlyDone = args.getOrNull(1) == "done"); CommandResult.info("Tasks cleared.") }
            else -> CommandResult.error("Usage: $usage")
        }
    }
}

class AliasCommand : Command {
    override val name = "alias"
    override val summary = "Create persistent command shortcuts"
    override val usage = "alias [name='command ...']"
    override val manual = """
        |alias — command shortcuts
        |
        |  alias                 list aliases
        |  alias yt='open youtube'
        |  alias yt open youtube (unquoted form also works)
        |  unalias yt            remove alias
        |  alias g='open $1'     with arguments: g maps opens Maps
        |  alias s='search $@'   $1..$9 one argument, $@ all, $# how many
        |Without $ the arguments go at the end: alias o='open'; o maps
        |Cannot override built-in commands so 'home'/'exit' always work.
        |Cannot call itself, form a cycle, or resolve to 'config apply'.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) {
            val a = ctx.store.aliases()
            return if (a.isEmpty()) CommandResult.info("(no aliases)")
            else CommandResult.ok(*a.map { (k, v) -> "alias $k='$v'" }.toTypedArray())
        }
        val joined = args.joinToString(" ")
        val (n, v) = if ('=' in args[0]) {
            joined.substringBefore('=').trim() to joined.substringAfter('=').trim().trim('\'', '"')
        } else {
            args[0] to args.drop(1).joinToString(" ")
        }
        rejectName(n, isBuiltin = { ctx.registry.find(it) != null })?.let { return CommandResult.error(it) }
        if (v.isBlank()) {
            val cur = ctx.store.alias(n) ?: return CommandResult.error("alias: $n not found")
            return CommandResult.ok("alias $n='$cur'")
        }
        AliasRules.reject(n, v, isBuiltin = { ctx.registry.find(it) != null }, existing = ctx.store.aliases())
            ?.let { return CommandResult.error(it) }
        ctx.store.setAlias(n, v)
        return CommandResult.info("alias $n='$v'")
    }

    companion object {
        val NAME = AliasRules.NAME

        /** null si el nombre es válido y no tapa un comando interno ni una salida de emergencia. */
        fun rejectName(name: String, isBuiltin: (String) -> Boolean): String? =
            AliasRules.rejectName(name, isBuiltin)
    }
}

class UnaliasCommand : Command {
    override val name = "unalias"
    override val summary = "Delete an alias"
    override val usage = "unalias <name>"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val n = args.firstOrNull() ?: return CommandResult.error("Usage: $usage")
        return if (ctx.store.removeAlias(n)) CommandResult.info("Alias $n removed.")
        else CommandResult.error("unalias: $n not found")
    }
}

class FavCommand : Command {
    override val name = "fav"
    override val aliases = listOf("favs")
    override val summary = "Favorite apps: list, add, remove, or launch by number"
    override val usage = "fav [add <app>|rm <n>|<n>]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val st = ctx.settings ?: return CommandResult.error("fav: settings unavailable")
        val favs = st.settings.value.favorites
        val first = args.firstOrNull()
        return when {
            first == null || first == "ls" ->
                if (favs.isEmpty()) CommandResult.info("(no favorites) Usage: fav add <app>")
                else CommandResult.ok(*favs.mapIndexed { i, q -> "%3d  %s".format(i + 1, q) }.toTypedArray())
            first == "add" -> {
                val q = args.drop(1).joinToString(" ").trim()
                when {
                    q.isEmpty() -> CommandResult.error("Usage: fav add <app>")
                    q in favs -> CommandResult.info("Already in favorites.")
                    else -> { st.update { it.copy(favorites = it.favorites + q) }; CommandResult.info("Added to favorites: $q") }
                }
            }
            first == "rm" || first == "del" -> {
                val i = idx(args.getOrNull(1)) ?: -1
                if (i !in favs.indices) CommandResult.error("Favorite not found.")
                else { st.update { s -> s.copy(favorites = s.favorites.filterIndexed { j, _ -> j != i }) }; CommandResult.info("Removed.") }
            }
            first.toIntOrNull() != null -> {
                val q = favs.getOrNull(first.toInt() - 1) ?: return CommandResult.error("Favorite not found.")
                ctx.android.openFav(q).toCmd()
            }
            else -> CommandResult.error("Usage: $usage")
        }
    }
}
