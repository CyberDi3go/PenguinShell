/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.SettingsStore
import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import io.github.cyberdi3go.penguinshell.data.ConfigDiff
import io.github.cyberdi3go.penguinshell.data.ConfigParser

/**
 * `config import` / `config reset`: primero enseña el diff y deja el cambio PENDIENTE;
 * solo se aplica con confirmación explícita (Intro en la línea vacía o `config apply`).
 * Cualquier otra orden lo cancela. Nunca ejecuta órdenes del archivo.
 *
 * Sin Android: recibe los alias como funciones para poder probarlo en JVM.
 */
class ConfigManager(
    private val settings: SettingsStore,
    private val aliases: () -> Map<String, String>,
    private val setAlias: (String, String) -> Unit,
    private val isBuiltin: (String) -> Boolean,
    /** 1.2.11: grupos de apps en el archivo de configuración. */
    private val tags: () -> Map<String, List<String>> = { emptyMap() },
    private val setTag: (String, List<String>) -> Unit = { _, _ -> },
) {
    data class Pending(val title: String, val plan: ConfigDiff.Plan)

    @Volatile var pending: Pending? = null
        private set

    val hasPending: Boolean get() = pending != null

    fun render(includeAliases: Boolean = true): String =
        ConfigParser.render(settings.settings.value, if (includeAliases) safeAliases() else emptyMap(), safeTags())

    /** Valida un archivo y, si cambia algo, deja la confirmación pendiente. */
    fun stage(bytes: ByteArray, source: String): CommandResult =
        stageResult(ConfigParser.parse(bytes, isBuiltin, safeAliases()), source)

    fun stage(text: String, source: String): CommandResult =
        stageResult(ConfigParser.parse(text, isBuiltin, safeAliases()), source)

    private fun stageResult(r: ConfigParser.Result, source: String): CommandResult {
        pending = null
        return when (r) {
            is ConfigParser.Result.Fail -> CommandResult(
                lines = listOf(OutputLine("config import: $source is invalid; no changes were made.", OutputLine.Kind.STDERR)) +
                    r.errors.map { OutputLine("  $it", OutputLine.Kind.STDERR) },
                exitCode = 1,
            )
            is ConfigParser.Result.Ok -> offer(
                "Import $source",
                ConfigDiff.plan(settings.settings.value, safeAliases(), r.parsed, safeTags()),
            )
        }
    }

    /** `config reset`: vuelve a los valores por defecto (alias y favoritas no se tocan). */
    fun stageReset(): CommandResult {
        val cur = settings.settings.value
        val target = TerminalSettings(favorites = cur.favorites)
        return offer("Reset to defaults", ConfigDiff.plan(cur, target))
    }

    private fun offer(title: String, plan: ConfigDiff.Plan): CommandResult {
        if (plan.isEmpty) {
            pending = null
            return CommandResult.info("config: no changes.")
        }
        pending = Pending(title, plan)
        val out = ArrayList<OutputLine>()
        out += OutputLine("$title: ${plan.lines.size} change(s):", OutputLine.Kind.INFO)
        plan.lines.take(MAX_SHOWN).forEach { out += OutputLine("  $it") }
        if (plan.lines.size > MAX_SHOWN) out += OutputLine("  ... and ${plan.lines.size - MAX_SHOWN} more")
        out += OutputLine(CONFIRM_HINT, OutputLine.Kind.INFO)
        return CommandResult(out)
    }

    /** Aplica lo pendiente. Devuelve SET_THEME si cambia el tema, para que la UI lo pinte. */
    fun apply(): CommandResult {
        val p = pending ?: return CommandResult.error("config apply: nothing pending")
        pending = null
        val before = settings.settings.value
        settings.update { p.plan.target }
        p.plan.aliases.forEach { (k, v) -> setAlias(k, v) }
        p.plan.tags.forEach { (k, v) -> setTag(k, v) }
        val lines = listOf(OutputLine("Applied: ${p.plan.lines.size} change(s).", OutputLine.Kind.INFO))
        val theme = settings.settings.value.themeId
        return if (theme != before.themeId) {
            CommandResult(lines, action = CommandResult.Action.SET_THEME, actionArg = theme)
        } else CommandResult(lines)
    }

    fun cancel(): Boolean {
        val had = pending != null
        pending = null
        return had
    }

    private fun safeAliases(): Map<String, String> = try { aliases() } catch (_: Exception) { emptyMap() }
    private fun safeTags(): Map<String, List<String>> = try { tags() } catch (_: Exception) { emptyMap() }

    companion object {
        const val MAX_SHOWN = 40
        const val CONFIRM_HINT = "Press Enter on an empty line (or type 'config apply') to apply; any other command cancels."
        const val CANCELLED = "config: pending changes cancelled."
    }
}
