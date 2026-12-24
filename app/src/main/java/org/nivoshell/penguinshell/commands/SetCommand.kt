/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.OutputLine
import org.nivoshell.penguinshell.data.ConfigSchema
import org.nivoshell.penguinshell.data.SettingsStoreImpl

/**
 * `set`: único sitio para cambiar ajustes visibles. Cada cambio se dice (`header: off → on`)
 * y se deshace con `set <clave> default`. `set NOMBRE=valor` sigue siendo `export`.
 */
class SetCommand : Command {
    override val name = "set"
    override val summary = "Cambia un ajuste (tema, letra, prompt, orden de apps y más)"
    override val usage = "set [clave [valor|default]]"
    override val manual = """
        |set — ajustes
        |
        |Uso
        |  set                    lista las claves y sus valores
        |  set <clave>            muestra el valor de una clave
        |  set <clave> <valor>    lo cambia y enseña 'clave: antes → después'
        |  set <clave> default    vuelve al valor inicial
        |
        |Ejemplos
        |  set user user
        |  set host localhost     prompt: user@localhost:~$
        |  set prompt-color green
        |  set hide-nav off
        |  set header on
        |  set keyboard auto off   no abre el teclado al entrar en la app o volver a ella
        |
        |Claves
        |${ConfigSchema.KEYS.joinToString("\n") { "  ${it.name.padEnd(14)}${it.allowed.padEnd(28)}${it.summary}" }}
        |
        |user y host: 1-32 caracteres de [A-Za-z0-9._-], sin empezar por '-' ni '.'.
        |Todos los cambios se guardan en el fichero de configuración (mira 'man config').
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
 // `set keyboard auto on|off` = `set keyboard-auto on|off`.
        val a = ConfigSchema.normalizeSetArgs(args)
 // Compatibilidad: «set NOMBRE=valor» define una variable de entorno, como antes.
        if (a.isNotEmpty() && '=' in a[0] && ConfigSchema.find(a[0].substringBefore('=')) == null) {
            return ExportCommand().execute(a, ctx)
        }
        val st = ctx.settings ?: return CommandResult.error("set: los ajustes no están disponibles")
        val cur = st.settings.value
        if (a.isEmpty()) {
            return CommandResult.ok(*ConfigSchema.KEYS.map { "${it.name.padEnd(14)}= ${it.get(cur).padEnd(10)} (${it.allowed})" }.toTypedArray())
        }
        val keyName = a[0]
        val key = ConfigSchema.find(keyName)
            ?: return CommandResult.error("set: clave desconocida '${keyName.take(40)}'. Claves: ${ConfigSchema.KEYS.joinToString(" ") { it.name }}")
        if (a.size == 1) return CommandResult.ok("${key.name} = ${key.get(cur)}")

        return when (val o = change(cur, key.name, a.drop(1).joinToString(" "))) {
            is Outcome.Invalid -> CommandResult.error(o.message)
            is Outcome.Same -> CommandResult.info("${key.name}: ${o.value} (sin cambios)")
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
            val key = ConfigSchema.find(keyName) ?: return Outcome.Invalid("set: clave desconocida '${keyName.take(40)}'")
            val raw = rawValue.trim()
            if (key.name == "notifications" && key.parse(raw) == null && !raw.equals("default", true)) {
                return Outcome.Invalid("set: el launcher no lee las notificaciones de Android, así que notifications siempre está en off")
            }
            val value = if (raw.equals("default", true)) key.default() else key.parse(raw)
                ?: return Outcome.Invalid("set: valor no válido para ${key.name}: '${raw.take(40)}' (${key.allowed})")
            val before = key.get(cur)
            val next = SettingsStoreImpl.sanitize(key.set(cur, value))
            val after = key.get(next)
            return if (before == after) Outcome.Same(after) else Outcome.Changed(next, before, after)
        }
    }
}
