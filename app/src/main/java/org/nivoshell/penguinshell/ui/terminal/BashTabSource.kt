/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

import org.nivoshell.penguinshell.api.LinuxPhase
import org.nivoshell.penguinshell.api.LinuxProvider
import org.nivoshell.penguinshell.core.TabCompletion
import org.nivoshell.penguinshell.core.WordCompletion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** -d (§24.9): respuesta del TAB con bash libre. */
sealed interface TabAnswer {
 /** Shell no libre, sin respuesta o palabra no completable con seguridad: no se toca la línea. */
    data object Unavailable : TabAnswer
 /** Palabras completas sin escapar; [truncated] = había más de las que caben (no se completa). */
    data class Words(val words: List<String>, val truncated: Boolean = false) : TabAnswer
}

/** Fuente que distingue «no se puede» de «no hay candidatos» y el tope de candidatos. */
interface RichCompletionSource : CompletionSource {
    suspend fun answer(line: String, cursor: Int): TabAnswer
}

/**
 * -d (§24.9): con bash libre usa `LinuxProvider.complete(word, kind)` de LÓGICA (la palabra viaja como dato
 * tras `--`). null → [TabAnswer.Unavailable]; centinela [WordCompletion.TRUNCATED] → lista con «…» y sin completar.
 * En el resto de casos (launcher, Linux parado…) delega en [base] como antes.
 */
class BashTabSource(
    private val base: CompletionSource,
    private val provider: () -> LinuxProvider?,
    private val isLauncherCommand: (String) -> Boolean,
 /** Órdenes del launcher y apps para la primera palabra. */
    private val firstWordExtras: () -> Collection<String> = { emptyList() },
    private val desktopEnabled: () -> Boolean = { false },
) : RichCompletionSource {
    private fun desktopWords(line: String, cursor: Int): List<String>? {
        if (cursor != line.length || (!line.startsWith("deb") && !line.startsWith("xf"))) return null
        return org.nivoshell.penguinshell.ui.desktop.DesktopCommand.words(line)
            .takeIf { it.isNotEmpty() && desktopEnabled() }
    }

    override suspend fun complete(line: String, cursor: Int): List<String> = desktopWords(line, cursor) ?: base.complete(line, cursor)

    override suspend fun answer(line: String, cursor: Int): TabAnswer {
        desktopWords(line, cursor)?.let { return TabAnswer.Words(it) }
        val l = line.substring(0, cursor.coerceIn(0, line.length))
        val p = provider() ?: return TabAnswer.Words(base.complete(line, cursor))
        val phase = runCatching { p.shellState.value.phase }.getOrDefault(LinuxPhase.UNAVAILABLE)
        val guest: (String) -> Boolean = { n -> runCatching { p.hasGuestCommand(n) }.getOrDefault(false) }
        if (phase != LinuxPhase.FREE || TabCompletion.plan(l, phase, isLauncherCommand, guest) != TabCompletion.Action.QUERY_BASH) {
            return TabAnswer.Words(base.complete(line, cursor))
        }
        val t = WordCompletion.target(l, l.length) ?: return TabAnswer.Unavailable
 // del segundo argumento en adelante, completion programable con la línea entera (apt install <paquete>,
 // sudo <orden>, git...). Lista vacía = bash no tiene nada (no se cae a ficheros); null = camino por palabra.
        val raw = (if (t.start > 0) withContext(Dispatchers.IO) { runCatching { p.completeLine(l) }.getOrNull() } else null)
            ?: withContext(Dispatchers.IO) { runCatching { p.complete(t.literal, t.kind) }.getOrNull() }
            ?: return TabAnswer.Unavailable
        return words(t.literal, raw, if (t.start == 0) runCatching { firstWordExtras() }.getOrDefault(emptyList()) else emptyList())
    }

    companion object {
        const val SHOWN_WHEN_TRUNCATED = 199
        const val MORE = "…"

 /** Limpia lo que devolvió bash (no confiable) y añade los extras de la primera palabra. */
        fun words(literal: String, raw: List<String>, extras: Collection<String>): TabAnswer.Words {
            val truncated = raw.any { it == WordCompletion.TRUNCATED }
            val list = (raw.filter { it != WordCompletion.TRUNCATED } + extras.filter { it.startsWith(literal) })
                .asSequence().map { TabCompletion.sanitize(it) }.filter { it.isNotEmpty() && it.startsWith(literal) }
                .distinct().sorted().toList()
            return TabAnswer.Words(if (truncated) list.take(SHOWN_WHEN_TRUNCATED) else list, truncated)
        }
    }
}
