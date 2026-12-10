/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.core.OutputLine
import io.github.cyberdi3go.penguinshell.data.ConfigSchema
import io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl

/**
 * `set`: único sitio para cambiar ajustes visibles. Cada cambio se dice (`header: off → on`)
 * y se deshace con `set <clave> default`. `set NOMBRE=valor` sigue siendo `export`.
 */
class SetCommand : Command {
    override val name = "set"
    override val summary = "Change a setting (theme, font, prompt, app-sort and more)"
    override val usage = "set [key [value|default]]"
    override val manual = """
        |set — settings
        |
        |Usage
        |  set                    list all keys and current values
        |  set <key>              show a key's value
        |  set <key> <value>      update it and print 'key: before → after'
        |  set <key> default      reset to default value
        |
        |Examples
        |  set user user
        |  set host localhost     prompt: user@localhost:~$
        |  set prompt-color green
        |  set hide-nav off
        |  set header on
        |  set keyboard auto off   do not open the keyboard when the app opens or returns
        |
        |Keys
        |${ConfigSchema.KEYS.joinToString("\n") { "  ${it.name.padEnd(14)}${it.allowed.padEnd(28)}${it.summary}" }}
        |
        |user and host: 1-32 chars of [A-Za-z0-9._-], cannot start with '-' or '.'.
        |All changes persist to the config file (see 'man config').
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
 // `set keyboard auto on|off` = `set keyboard-auto on|off`.
        val a = ConfigSchema.normalizeSetArgs(args)
 // Compatibilidad: «set NOMBRE=valor» define una variable de entorno, como antes.
        if (a.isNotEmpty() && '=' in a[0] && ConfigSchema.find(a[0].substringBefore('=')) == null) {
            return ExportCommand().execute(a, ctx)
        }
        val st = ctx.settings ?: return CommandResult.error("set: settings unavailable")
        val cur = st.settings.value
        if (a.isEmpty()) {
            return CommandResult.ok(*ConfigSchema.KEYS.map { "${it.name.padEnd(14)}= ${it.get(cur).padEnd(10)} (${it.allowed})" }.toTypedArray())
        }
        val keyName = a[0]
        val key = ConfigSchema.find(keyName)
            ?: return CommandResult.error("set: unknown key '${keyName.take(40)}'. Keys: ${ConfigSchema.KEYS.joinToString(" ") { it.name }}")
        if (a.size == 1) return CommandResult.ok("${key.name} = ${key.get(cur)}")

        return when (val o = change(cur, key.name, a.drop(1).joinToString(" "))) {
            is Outcome.Invalid -> CommandResult.error(o.message)
            is Outcome.Same -> CommandResult.info("${key.name}: ${o.value} (unchanged)")
            is Outcome.Changed -> {
                st.update { o.next }
                val applied = st.settings.value
                when (key.name) {
                    "user" -> ctx.env["USER"] = applied.user
                    "host" -> ctx.env["HOSTNAME"] = applied.host
                }
                val line = listOf(OutputLine("${key.name}: ${o.before} → ${o.after}", OutputLine.Kind.INFO))
                if (key.name == "theme") {
                    CommandResult(line, action = CommandResult.Action.SET_THEME, actionArg = applied.themeId)
                } else CommandResult(line)
            }
        }
    }

    sealed class Outcome {
        data class Changed(val next: TerminalSettings, val before: String, val after: String) : Outcome()
        data class Same(val value: String) : Outcome()
        data class Invalid(val message: String) : Outcome()
    }

    companion object {
 /** Lógica pura de `set <clave> <valor>`: valida y calcula los ajustes nuevos. */
        fun change(cur: TerminalSettings, keyName: String, rawValue: String): Outcome {
            val key = ConfigSchema.find(keyName) ?: return Outcome.Invalid("set: unknown key '${keyName.take(40)}'")
            val raw = rawValue.trim()
            if (key.name == "notifications" && key.parse(raw) == null && !raw.equals("default", true)) {
                return Outcome.Invalid("set: notifications is unavailable in this version (returning in 2.0)")
            }
            val value = if (raw.equals("default", true)) key.default() else key.parse(raw)
                ?: return Outcome.Invalid("set: invalid value for ${key.name}: '${raw.take(40)}' (${key.allowed})")
            val before = key.get(cur)
            val next = SettingsStoreImpl.sanitize(key.set(cur, value))
            val after = key.get(next)
            return if (before == after) Outcome.Same(after) else Outcome.Changed(next, before, after)
        }
    }
}
