/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.LinuxPhase
import io.github.cyberdi3go.penguinshell.api.LinuxProvider
import io.github.cyberdi3go.penguinshell.api.TerminalEngine
import io.github.cyberdi3go.penguinshell.ui.terminal.CompletionSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * `AppDependencies.completionSource` (play y full). Decide con [TabCompletion.plan]:
 * bash libre → consulta oculta (más órdenes del launcher y apps en la primera palabra); Linux
 * parado → Kotlin (launcher + caché del PATH + apps) sin arrancar nada; solo el argumento de una
 * orden de Linux arranca bash. Devuelve palabras SIN escapar y sin controles (la UI escapa).
 */
class LauncherCompletionSource(
    private val engine: () -> TerminalEngine?,
    private val isLauncherCommand: (String) -> Boolean,
    private val launcherNames: () -> Collection<String>,
    private val provider: () -> LinuxProvider,
 /** Arranca Linux para completar un argumento (la UI engancha la sesión). */
    private val startLinux: () -> Unit = {},
) : CompletionSource {

    override suspend fun complete(line: String, cursor: Int): List<String> {
        val l = line.substring(0, cursor.coerceIn(0, line.length))
        val p = provider()
        val phase = runCatching { p.shellState.value.phase }.getOrDefault(LinuxPhase.UNAVAILABLE)
        val guest: (String) -> Boolean = { n -> runCatching { p.hasGuestCommand(n) }.getOrDefault(false) }
        return when (TabCompletion.plan(l, phase, isLauncherCommand, guest)) {
            TabCompletion.Action.QUERY_BASH -> {
                val raw = withContext(Dispatchers.IO) { runCatching { p.completeWords(l) }.getOrNull() }
                if (raw == null) offline(l, p) else TabCompletion.fromBash(l, raw, extraFirstWord(l))
            }
            TabCompletion.Action.START_AND_QUERY -> {
                withContext(Dispatchers.Main.immediate) { runCatching { startLinux() } }
                var waited = 0
                while (runCatching { p.shellState.value.phase }.getOrNull() != LinuxPhase.FREE && waited < START_WAIT_MS) {
                    delay(100); waited += 100
                }
                withContext(Dispatchers.IO) { runCatching { p.completeWords(l) }.getOrNull() }
                    ?.let { TabCompletion.fromBash(l, it, emptyList()) } ?: emptyList()
            }
            TabCompletion.Action.OFFLINE -> offline(l, p)
            TabCompletion.Action.LAUNCHER -> withContext(Dispatchers.Default) {
                runCatching { engine()?.complete(l) }.getOrNull().orEmpty()
                    .map { it.trimEnd().substringAfterLast(' ') }.map { TabCompletion.sanitize(it) }.filter { it.isNotEmpty() }.distinct()
            }
            TabCompletion.Action.RAW_TAB, TabCompletion.Action.NONE -> emptyList()
        }
    }

    private fun extraFirstWord(l: String): List<String> =
        if (' ' in l) emptyList() else launcherNames().toList() + runCatching { engine()?.appLabels() }.getOrNull().orEmpty()

    private suspend fun offline(l: String, p: LinuxProvider): List<String> = withContext(Dispatchers.Default) {
        TabCompletion.offline(l, launcherNames(), runCatching { p.guestCommands() }.getOrDefault(emptySet()),
            runCatching { engine()?.appLabels() }.getOrNull().orEmpty())
    }

    companion object {
        const val START_WAIT_MS = 8_000
    }
}
