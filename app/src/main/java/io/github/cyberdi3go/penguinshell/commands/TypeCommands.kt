/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.AppMatcher
import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.core.OutputLine

/** 1.2.9: qué es un nombre (comando interno, alias o app), como `type` y `which` de bash. */
object NameKind {
    sealed class Kind {
        /** [canonical] es el nombre principal si [name] es un alias interno (p. ej. remind → notify). */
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
        if (args.isEmpty()) return CommandResult.error("Usage: $cmd <name>...")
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
            if (line == null) { missing++; out += OutputLine("$cmd: ${n.take(40)}: not found", OutputLine.Kind.STDERR) }
            else out += OutputLine(line)
        }
        return CommandResult(out, exitCode = if (missing > 0) 1 else 0)
    }
}

class TypeCommand : Command {
    override val name = "type"
    override val summary = "Tell if a name is a command, alias or app"
    override val usage = "type <name>..."
    override val manual = """
        |type — what a name runs
        |
        |  type ls        ls is a built-in command
        |  type yt        yt is aliased to 'open youtube'
        |  type maps      maps opens the app Maps (com.google.android.apps.maps)
        |See also: which
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        NameKind.run(args, ctx, name) { n, k -> describe(n, k) }

    companion object {
        fun describe(n: String, k: NameKind.Kind): String? = when (k) {
            is NameKind.Kind.Builtin ->
                if (k.canonical.equals(n, true)) "$n is a built-in command" else "$n is a built-in command (same as ${k.canonical})"
            is NameKind.Kind.Alias -> "$n is aliased to '${k.body}'"
            is NameKind.Kind.App -> "$n opens the app ${k.app.label} (${k.app.packageName})"
            NameKind.Kind.NotFound -> null
        }
    }
}

class WhichCommand : Command {
    override val name = "which"
    override val summary = "Show what a name resolves to"
    override val usage = "which <name>..."
    override val manual = """
        |which — short form of type
        |
        |  which ls       built-in
        |  which yt       alias: open youtube
        |  which maps     com.google.android.apps.maps
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        NameKind.run(args, ctx, name) { _, k -> short(k) }

    companion object {
        fun short(k: NameKind.Kind): String? = when (k) {
            is NameKind.Kind.Builtin -> "built-in"
            is NameKind.Kind.Alias -> "alias: ${k.body}"
            is NameKind.Kind.App -> k.app.packageName
            NameKind.Kind.NotFound -> null
        }
    }
}
