/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.AliasRules
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

/** Convierte «3» (1-based, como ve el usuario) en índice 0-based. */
private fun idx(s: String?): Int? = s?.toIntOrNull()?.minus(1)

class NotesCommand : Command {
    override val name = "notes"
    override val aliases = listOf("note")
    override val summary = "Notas rápidas guardadas en el móvil"
    override val usage = "notes [add <texto>|rm <n>|clear]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val s = ctx.store
        return when (args.firstOrNull()) {
            null, "ls", "list" -> {
                val n = s.notes()
                if (n.isEmpty()) CommandResult.info("(no hay notas) Uso: notes add <texto>")
                else CommandResult.ok(*n.mapIndexed { i, t -> "%3d  %s".format(i + 1, t) }.toTypedArray())
            }
            "add" -> {
                val t = args.drop(1).joinToString(" ")
                if (t.isBlank()) CommandResult.error("Uso: notes add <texto>")
                else { s.addNote(t); CommandResult.info("Nota guardada (${s.notes().size}).") }
            }
            "rm", "del" -> if (s.removeNote(idx(args.getOrNull(1)) ?: -1)) CommandResult.info("Nota borrada.")
                else CommandResult.error("No existe esa nota.")
            "clear" -> { s.clearNotes(); CommandResult.info("Notas borradas.") }
            else -> { s.addNote(args.joinToString(" ")); CommandResult.info("Nota guardada.") }
        }
    }
}

class TodoCommand : Command {
    override val name = "todo"
    override val summary = "Lista de tareas"
    override val usage = "todo [add <texto>|done <n>|undo <n>|rm <n>|clear [done]]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val s = ctx.store
        return when (args.firstOrNull()) {
            null, "ls", "list" -> {
                val t = s.todos()
                if (t.isEmpty()) CommandResult.info("(no hay tareas) Uso: todo add <texto>")
                else CommandResult.ok(*t.mapIndexed { i, x -> "%3d  [%s] %s".format(i + 1, if (x.done) "x" else " ", x.text) }.toTypedArray())
            }
            "add" -> {
                val t = args.drop(1).joinToString(" ")
                if (t.isBlank()) CommandResult.error("Uso: todo add <texto>")
                else { s.addTodo(t); CommandResult.info("Tarea añadida (${s.todos().size}).") }
            }
            "done" -> if (s.setTodoDone(idx(args.getOrNull(1)) ?: -1, true)) CommandResult.info("Hecho.")
                else CommandResult.error("No existe esa tarea.")
            "undo" -> if (s.setTodoDone(idx(args.getOrNull(1)) ?: -1, false)) CommandResult.info("Marcada como pendiente.")
                else CommandResult.error("No existe esa tarea.")
            "rm", "del" -> if (s.removeTodo(idx(args.getOrNull(1)) ?: -1)) CommandResult.info("Tarea borrada.")
                else CommandResult.error("No existe esa tarea.")
            "clear" -> { s.clearTodos(onlyDone = args.getOrNull(1) == "done"); CommandResult.info("Tareas borradas.") }
            else -> CommandResult.error("Uso: $usage")
        }
    }
}

class AliasCommand : Command {
    override val name = "alias"
    override val summary = "Crea atajos de órdenes que se conservan"
    override val usage = "alias [nombre='orden ...']"
    override val manual = """
        |alias — atajos de órdenes
        |
        |  alias                 lista los alias
        |  alias yt='open youtube'
        |  alias yt open youtube (también vale sin comillas)
        |  unalias yt            borra el alias
        |  alias g='open $1'     con argumentos: g maps abre Maps
        |  alias s='search $@'   $1..$9 un argumento, $@ todos, $# cuántos
        |Sin $, los argumentos van al final: alias o='open'; o maps
        |No puede sustituir a las órdenes propias: 'home' y 'exit' funcionan siempre.
        |No puede llamarse a sí mismo, formar un círculo ni acabar en 'config apply'.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) {
            val a = ctx.store.aliases()
            return if (a.isEmpty()) CommandResult.info("(no hay alias)")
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
            val cur = ctx.store.alias(n) ?: return CommandResult.error("alias: no existe $n")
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
    override val summary = "Borra un alias"
    override val usage = "unalias <nombre>"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val n = args.firstOrNull() ?: return CommandResult.error("Uso: $usage")
        return if (ctx.store.removeAlias(n)) CommandResult.info("Alias $n borrado.")
        else CommandResult.error("unalias: no existe $n")
    }
}

class FavCommand : Command {
    override val name = "fav"
    override val aliases = listOf("favs")
    override val summary = "Apps favoritas: listar, añadir, quitar o abrir por número"
    override val usage = "fav [add <app>|rm <n>|<n>]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val st = ctx.settings ?: return CommandResult.error("fav: los ajustes no están disponibles")
        val favs = st.settings.value.favorites
        val first = args.firstOrNull()
        return when {
            first == null || first == "ls" ->
                if (favs.isEmpty()) CommandResult.info("(no hay favoritas) Uso: fav add <app>")
                else CommandResult.ok(*favs.mapIndexed { i, q -> "%3d  %s".format(i + 1, q) }.toTypedArray())
            first == "add" -> {
                val q = args.drop(1).joinToString(" ").trim()
                when {
                    q.isEmpty() -> CommandResult.error("Uso: fav add <app>")
                    q in favs -> CommandResult.info("Ya está en favoritas.")
                    else -> { st.update { it.copy(favorites = it.favorites + q) }; CommandResult.info("Añadida a favoritas: $q") }
                }
            }
            first == "rm" || first == "del" -> {
                val i = idx(args.getOrNull(1)) ?: -1
                if (i !in favs.indices) CommandResult.error("No existe esa favorita.")
                else { st.update { s -> s.copy(favorites = s.favorites.filterIndexed { j, _ -> j != i }) }; CommandResult.info("Quitada.") }
            }
            first.toIntOrNull() != null -> {
                val q = favs.getOrNull(first.toInt() - 1) ?: return CommandResult.error("No existe esa favorita.")
                ctx.android.openFav(q).toCmd()
            }
            else -> CommandResult.error("Uso: $usage")
        }
    }
}
