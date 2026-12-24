/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.tabs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.nivoshell.penguinshell.api.LinuxProvider
import org.nivoshell.penguinshell.api.ShellSession
import org.nivoshell.penguinshell.core.HapticPolicy
import org.nivoshell.penguinshell.core.TabRules
import org.nivoshell.penguinshell.ui.linux.RawKeys
import org.nivoshell.penguinshell.ui.linux.SessionKeys
import org.nivoshell.penguinshell.ui.linux.VtScreen
import org.nivoshell.penguinshell.ui.terminal.ExtraKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** una pestaña extra: terminal Debian propia (proot + pty + bash) con su rejilla y scrollback. */
class TabTerm(val slot: Int, val script: String? = null, val title: String? = null) {
    val screen = VtScreen(80, 24).also { it.historyLimit = TabRules.SCROLLBACK }
    @Volatile var session: ShellSession? = null
    var version by mutableIntStateOf(0)
    var ctrlArmed by mutableStateOf(false)
    internal var starting = false
    internal var job: Job? = null
    internal var closed = false

    fun idle(): Boolean = screen.locked { TabRules.looksIdle(rowText(cursorRow), cursorCol) }
}

/**
 * estado de las pestañas. Índice 0 = la terminal de siempre (no la toca); 1.. = [tabs].
 * La sesión de cada pestaña se abre cuando su vista mide la rejilla ([onSize]); la salida se pinta en
 * su [VtScreen] desde [io]. Al salir bash (exit, Ctrl+D) la pestaña se cierra sola.
 */
class TabsController(
    private val scope: CoroutineScope,
    private val provider: () -> LinuxProvider,
    private val haptic: (HapticPolicy.Kind) -> Unit,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val main: CoroutineDispatcher = Dispatchers.Main,
    private val now: () -> Long = System::currentTimeMillis,
) {
    val tabs = mutableStateListOf<TabTerm>()
    var index by mutableIntStateOf(0)
        private set
 /** Primera pulsación de «×» con un programa en marcha: la segunda (antes de [TabRules.CLOSE_CONFIRM_MS]) cierra. */
    var closeArmed by mutableStateOf(false)
        private set
    private var closeArmedAt = 0L
 /** Sube con cada cambio de pestaña (animación sutil). */
    var switchTick by mutableIntStateOf(0)
        private set

    val total: Int get() = 1 + tabs.size
    val current: TabTerm? get() = if (index == 0) null else tabs.getOrNull(index - 1)

 /** `tab …` escrito en la línea. Devuelve el texto a mostrar (null = nada) y si es error. */
    fun command(args: List<String>): Pair<String?, Boolean> = when (val c = TabRules.parse(args)) {
        TabRules.Cmd.New -> newTab()?.let { it to true } ?: (null to false)
        TabRules.Cmd.List -> list() to false
        TabRules.Cmd.Next -> { next(); null to false }
        is TabRules.Cmd.Go -> if (c.n > total) "tab: no existe la pestaña ${c.n} (hay ${total})" to true else { select(c.n - 1); null to false }
        is TabRules.Cmd.Close -> close(c.n?.minus(1) ?: index)?.let { it to true } ?: (null to false)
        is TabRules.Cmd.Bad -> c.message to true
    }

    fun list(): String = buildString {
        for (i in 0 until total) {
            if (i > 0) append('\n')
            append(if (i == index) "* " else "  ").append(i + 1).append("  ")
            append(if (i == 0) "terminal principal" else (tabs[i - 1].title ?: "debian") + if (tabs[i - 1].session == null) " (arrancando)" else "")
        }
    }

 /** Abre una pestaña y salta a ella. Devuelve el motivo si no se puede. */
    fun newTab(script: String? = null, title: String? = null): String? {
        if (!TabRules.canAdd(total)) { haptic(HapticPolicy.Kind.HistoryEdge); return "tab: no caben más (máximo ${TabRules.MAX} pestañas)" }
        val reason = runCatching { provider().tabUnavailableReason() }.getOrElse { "tab: Linux no está disponible" }
        if (reason != null) { haptic(HapticPolicy.Kind.HistoryEdge); return reason }
        val t = TabTerm(TabRules.freeSlot(tabs.map { it.slot }.toSet()), script, title)
        tabs.add(t)
        moveTo(tabs.size)
        haptic(HapticPolicy.Kind.Execute)
        return null
    }

    fun select(i: Int) {
        val target = i.coerceIn(0, total - 1)
        if (target == index) return
        moveTo(target)
        haptic(HapticPolicy.Kind.HistoryStep)
    }

 /**
 * la app pasa a primer/segundo plano. Al volver, se toca la pestaña visible para que no cuente
 * el tiempo fuera como ocio de esa pestaña (y el reposo no la cierre al instante).
 */
    fun onForeground(on: Boolean) {
        if (on) current?.let { runCatching { provider().touchTab(it.slot) } }
        notifyWatch(on)
    }

    private var foreground = true

    private fun notifyWatch(on: Boolean = foreground) {
        foreground = on
        runCatching { provider().setTabWatch(on, current?.slot) }
    }

    fun next() { if (total > 1) select(TabRules.next(index, total)) }

 /** Botón «×»: con un programa en marcha pide una segunda pulsación. */
    fun closeButton() {
        val t = current ?: return
        val armedStill = closeArmed && now() - closeArmedAt <= TabRules.CLOSE_CONFIRM_MS
        if (!t.idle() && t.session != null && !armedStill) {
            closeArmed = true
            closeArmedAt = now()
            haptic(HapticPolicy.Kind.HistoryEdge)
            scope.launch(main) {
                delay(TabRules.CLOSE_CONFIRM_MS)
                if (now() - closeArmedAt >= TabRules.CLOSE_CONFIRM_MS) closeArmed = false
            }
            return
        }
        close(index)
    }

 /** Cierra la pestaña [i] (desde 0). La 0 es la principal y no se cierra. */
    fun close(i: Int): String? {
        if (i == 0) return "tab: la pestaña 1 es la terminal principal ('exit' sale de Linux ahí)"
        val t = tabs.getOrNull(i - 1) ?: return "tab: no existe la pestaña ${i + 1}"
        remove(t)
        runCatching { t.session?.close() }
        t.job?.cancel()
        haptic(HapticPolicy.Kind.Execute)
        return null
    }

    private fun remove(t: TabTerm) {
        val i = tabs.indexOf(t)
        if (i < 0) return
        t.closed = true
 // si se cierra una pestaña de fondo, nos quedamos en la misma (el indicador n/N se
 // actualiza solo; sin animación ni teclado, sin saltos).
 // si desaparece la visible y volvemos a la 1, current y staying eran ambos null
 // y no se avisaba ni se incrementaba switchTick (teclado y visibleSlot se quedaban viejos).
        val closedVisible = current === t
        val staying = if (!closedVisible) current else null
        val newIndex = TabRules.afterClose(index, i + 1, total)
        tabs.removeAt(i)
        index = newIndex
        if (closedVisible || current !== staying) {
            closeArmed = false
            switchTick++
            notifyWatch()
            current?.let { runCatching { provider().touchTab(it.slot) } }
        }
    }

    private fun moveTo(i: Int) {
        index = i
        closeArmed = false
        switchTick++
        notifyWatch()
        current?.let { runCatching { provider().touchTab(it.slot) } }
    }

 /** La vista de [t] midió [cols]×[rows]: la primera vez abre la sesión; luego, redimensiona. */
    fun onSize(t: TabTerm, cols: Int, rows: Int) {
        t.screen.resize(cols, rows)
        t.version++
        val s = t.session
        if (s != null) { runCatching { s.resize(cols, rows) }; return }
        start(t, cols, rows)
    }

 /** si abrir la sesión falló, un toque en la pestaña lo vuelve a intentar. */
    fun retry(t: TabTerm) {
        if (t.session == null && !t.starting && !t.closed) start(t, t.screen.cols, t.screen.rows)
    }

    private fun start(t: TabTerm, cols: Int, rows: Int) {
        if (t.starting || t.closed) return
        t.starting = true
        t.job = scope.launch(io) {
            val opened = runCatching { if (t.script == null) provider().openTab(t.slot, cols, rows) else provider().openTab(t.slot, cols, rows, t.script) }.getOrNull()
            if (opened == null) {
 // permite reintentar (toque o nuevo tamaño); antes quedaba bloqueada para siempre.
                t.starting = false
                withContext(main) {
                    t.screen.feed("tab: no se pudo arrancar Debian (mira 'linux log'). Toca para reintentar.\r\n")
                    t.version++
                }
                return@launch
            }
            if (t.closed) { runCatching { opened.close() }; return@launch }
            t.session = opened
 // El tamaño pudo cambiar mientras arrancaba.
            runCatching { opened.resize(t.screen.cols, t.screen.rows) }
            opened.output.collect { chunk ->
                // A sequence that the grid cannot take must cost this screen, never the whole app.
                runCatching { t.screen.feed(chunk) }.onFailure { t.screen.reset() }
                withContext(main) { t.version++ }
            }
 // Salió bash (exit, Ctrl+D) o se cerró por reposo: la pestaña desaparece sin ruido.
            withContext(main) { if (!t.closed) remove(t) }
        }
    }

 /** Teclado crudo de la pestaña activa (letras, Intro, Retroceso, Ctrl+letra). */
    fun rawInput(s: String) {
        val t = current ?: return
        if (s.isEmpty()) return
        val out = RawKeys.resolve(s, t.ctrlArmed)
        t.ctrlArmed = false
        t.session?.write(out)
    }

 /** Tecla de la fila extra en la pestaña activa. */
    fun extraKey(key: ExtraKey) {
        val t = current ?: return
        if (key == ExtraKey.CTRL) { t.ctrlArmed = !t.ctrlArmed; return }
        val armed = t.ctrlArmed
        t.ctrlArmed = false
        if (armed && key == ExtraKey.ESC) return
        val seq = SessionKeys.forKey(key)?.let { SessionKeys.arrow(it, t.screen.appCursorKeys) } ?: key.insert ?: return
        t.session?.write(seq)
    }

 /** Al cerrar la app (onCleared): no deja procesos huérfanos. */
    fun closeAll() {
        tabs.toList().forEach { t -> t.closed = true; runCatching { t.session?.close() }; t.job?.cancel() }
        tabs.clear()
        index = 0
    }
}
