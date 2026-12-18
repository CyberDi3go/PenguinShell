/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

/**
 * la parte de la UI.
 *
 * - Con una orden de Linux en primer plano (python, vim, ssh…) TAB manda `\t` al pty.
 * - Con bash libre o Linux parado, TAB pide candidatos a [CompletionSource] (LÓGICA) y la UI:
 * un candidato → lo completa; varios → completa el prefijo común; doble TAB (500 ms) → lista
 * en columnas en el scrollback. Los candidatos SOLO se insertan como texto; nunca se ejecutan.
 * - Seguridad (QA): todo candidato se limpia de controles C0/C1, ANSI y saltos de línea, y se
 * inserta escapado como hace readline; las listas en columnas también se sanean.
 */
interface CompletionSource {
 /**
 * Candidatos para [line] con el cursor en [cursor]. Cada candidato es la palabra COMPLETA
 * (sin comillas ni escapes), como los da `compgen`; los directorios terminan en `/`.
 * Puede tardar (consulta oculta a bash); se llama fuera del hilo principal.
 */
    suspend fun complete(line: String, cursor: Int): List<String>
}

/** A dónde va una pulsación de TAB. */
enum class TabTarget { SEND_TO_PTY, COMPLETE }

object TabRouter {
 /**
 * [fullScreen]: rejilla VT a la vista (vim, less, top). [foregroundProgram]: hay una orden
 * de Linux en marcha (no bash libre en su prompt).
 */
    fun route(linuxOn: Boolean, fullScreen: Boolean, foregroundProgram: Boolean): TabTarget =
        if (linuxOn && (fullScreen || foregroundProgram)) TabTarget.SEND_TO_PTY else TabTarget.COMPLETE
}

/** Limpieza de candidatos y de lo que se pinta en las listas. */
object CandidateText {
    const val MAX_LEN = 1024
    fun clean(s: String): String = PromptText.sanitize(s, MAX_LEN)
}

/** Escapado al estilo readline (`rl_filename_quoting`): barra invertida delante de lo especial. */
object ReadlineQuote {
    private const val SPECIAL = " \t\\'\"$`;|&<>()*?[]{}!@:="

    fun quote(word: String): String {
        val sb = StringBuilder(word.length + 8)
        word.forEachIndexed { i, ch ->
            val atStart = i == 0
            when {
                ch in SPECIAL -> sb.append('\\').append(ch)
 // `#` solo es especial al principio de la palabra; `~` se deja (es ~/).
                atStart && ch == '#' -> sb.append('\\').append(ch)
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

 /** Quita los escapes de [word] tal y como bash los quitaría (para comparar con candidatos). */
    fun unquote(word: String): String {
        val sb = StringBuilder(word.length)
        var i = 0
        var quote: Char? = null
        while (i < word.length) {
            val ch = word[i]
            when {
                quote != null && ch == quote -> quote = null
                quote == null && (ch == '\'' || ch == '"') -> quote = ch
                ch == '\\' && quote != '\'' && i + 1 < word.length -> { sb.append(word[i + 1]); i++ }
                else -> sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }
}

/** Resultado de aplicar candidatos a la línea. */
sealed interface TabResult {
    data object None : TabResult
 /** Texto nuevo de la línea y posición del cursor. [ambiguous]: quedan varias opciones. */
    data class Edit(val text: String, val cursor: Int, val ambiguous: List<String> = emptyList()) : TabResult
 /** No se puede avanzar más: varias opciones (se listan con doble TAB). */
    data class Ambiguous(val options: List<String>) : TabResult
}

object TabCompleter {

 /** Separadores de palabra de readline (sin escapar). */
    private const val BREAKS = " \t\n\"'@><=;|&(:"

 /** Inicio de la palabra que acaba en [cursor], respetando `\ ` escapados y comillas abiertas. */
    fun wordStart(line: String, cursor: Int): Int {
        val end = cursor.coerceIn(0, line.length)
        var start = 0
        var i = 0
        var quote: Char? = null
        while (i < end) {
            val ch = line[i]
            when {
                ch == '\\' && quote != '\'' -> i++
                quote != null -> if (ch == quote) quote = null
                ch == '\'' || ch == '"' -> { quote = ch; start = i }
                ch in BREAKS -> start = i + 1
            }
            i++
        }
        return start.coerceAtMost(end)
    }

    fun commonPrefix(items: List<String>): String {
        if (items.isEmpty()) return ""
        var p = items[0]
        for (s in items) {
            var n = 0
            val max = minOf(p.length, s.length)
            while (n < max && p[n] == s[n]) n++
            p = p.substring(0, n)
            if (p.isEmpty()) break
        }
 // No partir un par sustituto.
        if (p.isNotEmpty() && p.last().isHighSurrogate()) p = p.dropLast(1)
        return p
    }

 /** Limpia, quita vacíos y duplicados, respeta el orden de la fuente. */
    fun cleanCandidates(raw: List<String>): List<String> =
        raw.asSequence().map { CandidateText.clean(it) }.filter { it.isNotEmpty() }.distinct().take(MAX_CANDIDATES).toList()

    const val MAX_CANDIDATES = 2000

 /**
 * Aplica [raw] a [line] con el cursor en [cursor]. Nunca ejecuta: solo devuelve texto.
 * Un candidato → palabra completa escapada + espacio (o nada si acaba en `/`).
 * Varios → el prefijo común si alarga lo escrito; si no, [TabResult.Ambiguous].
 */
    fun apply(line: String, cursor: Int, raw: List<String>): TabResult {
        val cands = cleanCandidates(raw)
        if (cands.isEmpty()) return TabResult.None
        val cur = cursor.coerceIn(0, line.length)
        if (EditLine(line, cur).position != cur) return TabResult.None
        val start = wordStart(line, cur)
        val typedRaw = line.substring(start, cur)
        val typed = ReadlineQuote.unquote(typedRaw)
        val before = line.substring(0, start)
        val after = line.substring(cur)
 // Con comillas abiertas se deja el escapado de bash dentro de ellas: se quitan y se escapa todo.
        val prefixQuoteDrop = typedRaw.startsWith("'") || typedRaw.startsWith("\"")
        val head = before
        fun edit(word: String, suffix: String, amb: List<String> = emptyList()): TabResult.Edit {
            val ins = ReadlineQuote.quote(word) + suffix
            val text = head + ins + after
            return TabResult.Edit(text, head.length + ins.length, amb)
        }
        if (cands.size == 1) {
            val c = cands[0]
            val suffix = if (c.endsWith("/")) "" else if (after.startsWith(" ")) "" else " "
            return edit(c, suffix)
        }
        val common = commonPrefix(cands)
        val grows = common.startsWith(typed) && (common.length > typed.length || prefixQuoteDrop)
        return if (grows) {
            edit(common, "", cands)
        } else {
            TabResult.Ambiguous(cands)
        }
    }
}

/** Dos TAB en [windowMs] sobre la misma línea = doble TAB. */
class DoubleTab(private val windowMs: Long = WINDOW_MS) {
    private var lastAt = Long.MIN_VALUE
    private var lastText: String? = null
    private var lastCursor = -1

 /** Devuelve true si esta pulsación es la segunda de un doble TAB. */
    fun press(nowMs: Long, textAfterFirst: String, cursor: Int = textAfterFirst.length): Boolean {
        val double = lastText == textAfterFirst && lastCursor == cursor &&
            lastAt != Long.MIN_VALUE && nowMs - lastAt in 0..windowMs
        if (double) {
            reset()
        } else {
            lastAt = nowMs
            lastText = textAfterFirst
            lastCursor = cursor
        }
        return double
    }

 /** Lo que quedó en la línea tras la primera pulsación (si cambió por el completado). */
    fun updateText(text: String, cursor: Int = text.length) {
        if (lastText != null) { lastText = text; lastCursor = cursor }
    }

    fun reset() { lastAt = Long.MIN_VALUE; lastText = null; lastCursor = -1 }

    companion object { const val WINDOW_MS = 500L }
}

/** Lista en columnas como `ls` / readline: orden por columnas, separadas por dos espacios. */
object CompletionColumns {
 /** como bash (`Display all N possibilities`), pero sin pregunta: se muestran 100 y «… N more». */
    const val MAX_SHOWN = 100
    private const val GAP = 2

    fun layout(raw: List<String>, width: Int): List<String> {
        val items = raw.map { CandidateText.clean(it) }.filter { it.isNotEmpty() }
        if (items.isEmpty()) return emptyList()
        val w = width.coerceAtLeast(10)
        val shown = items.take(MAX_SHOWN).map { if (it.length > w) PromptText.sanitize(it, w - 1) + "…" else it }
        val colW = (shown.maxOf { it.length } + GAP).coerceAtMost(w + GAP)
        val cols = ((w + GAP) / colW).coerceAtLeast(1)
        val rows = (shown.size + cols - 1) / cols
        val out = ArrayList<String>(rows + 1)
        for (r in 0 until rows) {
            val sb = StringBuilder()
            for (c in 0 until cols) {
                val idx = c * rows + r
                if (idx >= shown.size) break
                val s = shown[idx]
                val last = c == cols - 1 || (c + 1) * rows + r >= shown.size
                sb.append(s)
                if (!last) repeat(colW - s.length) { sb.append(' ') }
            }
            out += sb.toString().trimEnd()
        }
        if (items.size > MAX_SHOWN) out += "… ${items.size - MAX_SHOWN} more"
        return out
    }
}

/** Lo que la UI necesita del ViewModel para TAB (lo implementa el adaptador de TerminalApp). */
interface TabHost {
    val text: String
    val cursor: Int
    fun setInput(text: String, cursor: Int)
 /** Pinta [rows] en el scrollback (la línea de órdenes sigue debajo con lo escrito). */
    fun showList(rows: List<String>)
    val columns: Int
}

/**
 * Controlador de TAB (sin Android): pide candidatos, aplica el resultado y decide el doble TAB.
 * Si la línea cambia mientras llega la respuesta, la respuesta se descarta.
 */
class TabController(
    private val source: CompletionSource,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val doubleTab = DoubleTab()

    suspend fun press(host: TabHost, pressedAt: Long = now()) {
        pressIfCurrent(host, pressedAt) { true }
    }

    /** Devuelve false si la consulta caducó o se canceló. */
    internal suspend fun pressIfCurrent(host: TabHost, pressedAt: Long, active: () -> Boolean): Boolean {
        val text = host.text
        val cursor = host.cursor
        if (cursor !in 0..text.length || EditLine(text, cursor).position != cursor || !active()) {
            doubleTab.reset()
            return false
        }
        val isDouble = doubleTab.press(pressedAt, text, cursor)
        val answer = try {
            if (source is RichCompletionSource) source.answer(text, cursor)
            else TabAnswer.Words(source.complete(text, cursor))
        } catch (e: kotlinx.coroutines.CancellationException) {
            doubleTab.reset()
            throw e
        } catch (_: Exception) {
            TabAnswer.Unavailable
        }
        // Un programa puede haber tomado el terminal sin cambiar el texto
        // visible. Una respuesta anterior nunca se convierte en entrada cruda.
        if (host.text != text || host.cursor != cursor || !active() || answer !is TabAnswer.Words) {
            doubleTab.reset()
            return false
        }
        if (answer.truncated) {
            host.showList(CompletionColumns.layout(answer.words, host.columns) + BashTabSource.MORE)
            return true
        }
        when (val r = TabCompleter.apply(text, cursor, answer.words)) {
            TabResult.None -> Unit
            is TabResult.Edit -> {
                host.setInput(r.text, r.cursor)
                doubleTab.updateText(r.text, r.cursor)
                if (isDouble && r.ambiguous.isNotEmpty()) host.showList(CompletionColumns.layout(r.ambiguous, host.columns))
            }
            is TabResult.Ambiguous -> if (isDouble) host.showList(CompletionColumns.layout(r.options, host.columns))
        }
        return true
    }
}

/**
 * Tecla TAB (fila extra y teclado físico). Sin [CompletionSource] de LÓGICA se comporta como en
 * Con fuente: [TabRouter] decide entre `\t` al pty y completar.
 */
class TabKeyDispatcher(
    private val launch: (suspend () -> Unit) -> Unit,
    private val source: () -> CompletionSource?,
    private val linuxOn: () -> Boolean,
    private val fullScreen: () -> Boolean,
    private val foregroundProgram: () -> Boolean,
 /** `\t` real al pty. TODO(LÓGICA): hoy va por el TAB del ViewModel. */
    private val sendTab: () -> Unit,
    private val legacy: () -> Unit,
    private val host: TabHost,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private var controllerFor: CompletionSource? = null
    private var controller: TabController? = null
    private var busy = false
    private data class Request(val text: String, val cursor: Int, val at: Long) {
        fun matches(host: TabHost): Boolean = text == host.text && cursor == host.cursor
    }
    private var queued: Request? = null

    fun onTab() {
        val src = source()
        if (src == null) { legacy(); return }
        val linux = linuxOn()
        if (TabRouter.route(linux, fullScreen(), foregroundProgram()) == TabTarget.SEND_TO_PTY) {
            queued = null
            sendTab()
            return
        }
        // Un solo TAB adicional mientras se espera. Recordar exactamente qué
        // se estaba editando al pulsarlo, no completar una línea posterior.
        val request = Request(host.text, host.cursor, now())
        if (busy) { queued = request; return }
        val ctrl = if (controllerFor === src) controller!! else TabController(src, now).also { controller = it; controllerFor = src }
        val active = {
            source() === src && linuxOn() == linux &&
                TabRouter.route(linux, fullScreen(), foregroundProgram()) == TabTarget.COMPLETE
        }
        busy = true
        launch {
            try {
                val current = request.matches(host) && ctrl.pressIfCurrent(host, request.at, active)
                val again = queued
                if (again != null) {
                    val sameRequest = again.text == request.text && again.cursor == request.cursor
                    if ((sameRequest && current) || (!sameRequest && again.matches(host))) {
                        ctrl.pressIfCurrent(host, again.at, active)
                    }
                }
            } finally {
                busy = false
                queued = null
            }
        }
    }
}
