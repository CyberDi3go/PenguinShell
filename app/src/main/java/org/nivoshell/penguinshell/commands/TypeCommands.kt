/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.OutputLine

/** 1.2.9: qué es un nombre (comando interno, alias o app), como `type` y `which` de bash. */
object NameKind {
    sealed class Kind {
        /** [canonical] es el nombre principal si [name] es un alias interno (p. ej. notifs → notif). */
        data class Builtin(val canonical: String) : Kind()
        data class Alias(val body: String) : Kind()
        data class App(val app: AppMatcher.App) : Kind()
        data object NotFound : Kind()
    }

    fun of(
        name: String,
        builtin: (String) -> String?,
        alias: (String) -> String?,
        apps: () -> List<AppMatcher.App>,
    ): Kind {
        builtin(name)?.let { return Kind.Builtin(it) }
        alias(name)?.let { return Kind.Alias(it) }
        val m = AppMatcher.resolve(name, apps())
        return if (m is AppMatcher.Match.One) Kind.App(m.app) else Kind.NotFound
    }

    fun run(args: List<String>, ctx: CommandContext, cmd: String, render: (String, Kind) -> String?): CommandResult {
        if (args.isEmpty()) return CommandResult.error("Uso: $cmd <nombre>...")
        val out = ArrayList<OutputLine>()
        var missing = 0
        for (n in args.take(20)) {
            val k = of(
                n,
                builtin = { ctx.registry.find(it)?.name },
                alias = { try { ctx.store.alias(it) } catch (_: Exception) { null } },
                apps = ctx.apps,
            )
            val line = render(n, k)
            if (line == null) { missing++; out += OutputLine("$cmd: ${n.take(40)}: no se encuentra", OutputLine.Kind.STDERR) }
            else out += OutputLine(line)
        }
        return CommandResult(out, exitCode = if (missing > 0) 1 else 0)
    }
}

class TypeCommand : Command {
    override val name = "type"
    override val summary = "Dice si un nombre es una orden, un alias o una app"
    override val usage = "type <nombre>..."
    override val manual = """
        |type — qué abre un nombre
        |
        |  type ls        ls es una orden propia
        |  type yt        yt es un alias de 'open youtube'
        |  type maps      maps abre la app Maps (com.google.android.apps.maps)
        |Relacionada: which
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        NameKind.run(args, ctx, name) { n, k -> describe(n, k) }

    companion object {
        fun describe(n: String, k: NameKind.Kind): String? = when (k) {
            is NameKind.Kind.Builtin ->
                if (k.canonical.equals(n, true)) "$n es una orden propia" else "$n es una orden propia (igual que ${k.canonical})"
            is NameKind.Kind.Alias -> "$n es un alias de '${k.body}'"
            is NameKind.Kind.App -> "$n abre la app ${k.app.label} (${k.app.packageName})"
            NameKind.Kind.NotFound -> null
        }
    }
}

class WhichCommand : Command {
    override val name = "which"
    override val summary = "Dice a qué corresponde un nombre"
    override val usage = "which <nombre>..."
    override val manual = """
        |which — versión corta de type
        |
        |  which ls       propia
        |  which yt       alias: open youtube
        |  which maps     com.google.android.apps.maps
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        NameKind.run(args, ctx, name) { _, k -> short(k) }

    companion object {
        fun short(k: NameKind.Kind): String? = when (k) {
            is NameKind.Kind.Builtin -> "orden propia"
            is NameKind.Kind.Alias -> "alias: ${k.body}"
            is NameKind.Kind.App -> k.app.packageName
            NameKind.Kind.NotFound -> null
        }
    }
}
