/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.core.AppTags
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.TextLayout

/** 1.2.10: grupos de apps. `apps @games` filtra por grupo. */
class TagCommand : Command {
    override val name = "tag"
    override val aliases = listOf("tags")
    override val summary = "Agrupa apps: tag games add steam, apps @games"
    override val usage = "tag [grupo [add|rm <app> | del]]"
    override val manual = """
        |tag — grupos de apps
        |
        |  tag                     lista los grupos
        |  tag games               apps del grupo
        |  tag games add steam     añade una app (bastan unas letras)
        |  tag games rm steam      la quita
        |  tag games del           borra el grupo
        |  apps @games             igual que 'tag games'
        |Nombres de grupo: de 1 a 24 caracteres de a-z 0-9 _ -. Van en la copia de seguridad.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val tags = ctx.store.tags()
        if (args.isEmpty()) {
            if (tags.isEmpty()) return CommandResult.info("(no hay grupos) Prueba: tag juegos add <app>")
            val installed = ctx.apps().mapTo(HashSet()) { it.packageName }
            return CommandResult.ok(*tags.toSortedMap().map { (g, l) -> "$g (${countInstalled(l, installed)})" }.toTypedArray())
        }
        val group = AppTags.normName(args[0]) ?: return CommandResult.error("tag: nombre de grupo no válido (1-24 de a-z 0-9 _ -)")
        val sub = args.getOrNull(1)?.lowercase()
        val query = args.drop(2).joinToString(" ").trim()
        return when (sub) {
            null -> list(group, tags[group], ctx)
            "add" -> {
                val app = pick(query, ctx) ?: return notOne(query, ctx)
                ctx.store.addTag(group, app.packageName)?.let { CommandResult.error(it) }
                    ?: CommandResult.info("${app.label} añadida a $group.")
            }
            "rm", "remove" -> {
                val pkg = (pick(query, ctx)?.packageName ?: query.takeIf { AppTags.validPackage(it) })
                    ?: return notOne(query, ctx)
                if (ctx.store.removeTag(group, pkg)) CommandResult.info("Quitada de $group.")
                else CommandResult.error("tag: no está en $group")
            }
            "del", "delete" -> if (ctx.store.deleteTagGroup(group)) CommandResult.info("Grupo $group borrado.")
                else CommandResult.error("tag: no existe el grupo $group")
            else -> CommandResult.error("Uso: $usage")
        }
    }

    private fun pick(q: String, ctx: CommandContext): AppMatcher.App? {
        if (q.isEmpty()) return null
        return (AppMatcher.resolve(q, ctx.apps()) as? AppMatcher.Match.One)?.app
    }

    private fun notOne(q: String, ctx: CommandContext): CommandResult {
        if (q.isEmpty()) return CommandResult.error("Uso: $usage")
        val m = AppMatcher.resolve(q, ctx.apps())
        return if (m is AppMatcher.Match.Many) {
            CommandResult.error("tag: varias apps coinciden con '${q.take(30)}': " + m.apps.take(5).joinToString(", ") { it.label })
        } else CommandResult.error("tag: ninguna app coincide con '${q.take(30)}'")
    }

    companion object {
        /** Lista el grupo con el mismo formato que `apps`. Las apps desinstaladas se omiten. */
        fun list(group: String, pkgs: List<String>?, ctx: CommandContext): CommandResult {
            if (pkgs.isNullOrEmpty()) return CommandResult.error("tag: no existe el grupo $group")
            val byPkg = ctx.apps().associateBy { it.packageName }
            val apps = pkgs.mapNotNull { byPkg[it] }.sortedBy { it.label.lowercase() }
            if (apps.isEmpty()) return CommandResult.info("($group: sin apps instaladas)")
            return CommandResult.ok(*rows(apps, ctx.columns).toTypedArray())
        }

        /** 1.2.11: solo cuentan las apps instaladas (si no hay lista de apps, todas). */
        fun countInstalled(pkgs: List<String>, installed: Set<String>): Int =
            if (installed.isEmpty()) pkgs.size else pkgs.count { it in installed }

        fun rows(apps: List<AppMatcher.App>, c: Int): List<String> {
            val labelW = if (c <= 0) 28 else apps.maxOf { it.label.length }.coerceIn(8, maxOf(8, minOf(28, c / 2 - 2)))
            return apps.flatMap { TextLayout.row(it.label, it.packageName, labelW, c) }
        }
    }
}
