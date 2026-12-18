/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.api.SessionPredictor
import io.github.cyberdi3go.penguinshell.api.ShellSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 2.0.0-alpha1: une una [ShellSession] con la terminal, sin Compose ni Android (se prueba en JVM).
 * Recoge la salida (quitando ANSI y armando líneas), manda el tamaño al pty al cambiar y avisa
 * una sola vez cuando la sesión termina.
 */
class LinuxSessionController(
    private val session: ShellSession,
    private val scope: CoroutineScope,
 /** (columnas, filas) visibles; se reenvía a [ShellSession.resize] al cambiar. */
    private val size: Flow<Pair<Int, Int>>,
    private val sink: Sink,
 /** predictor de LÓGICA ([io.github.cyberdi3go.penguinshell.api.LinuxProvider.predictor]), o null. */
    predictor: SessionPredictor? = null,
 /** [io.github.cyberdi3go.penguinshell.api.LinuxProvider.echoEnabled], o null si no hay. */
    private val providerEcho: () -> Boolean? = { null },
 /** historial compartido (un solo historial entre el launcher y Linux). */
    val history: DefaultSessionPredictor = DefaultSessionPredictor(),
 /** si no es null, el filtrado ANSI y el armado de líneas van en este dispatcher (no en el hilo principal). */
    private val processDispatcher: CoroutineDispatcher? = null,
) {
    interface Sink {
        fun onOutput(chunk: LineChunk)
 /** [lastLine] = línea en curso que quedaba sin `\n`, o null. */
        fun onEnded(lastLine: String?)
 /** pantalla completa cambiada ([screen] = rejilla) o terminada (null). */
        fun onScreen(screen: VtScreen?) {}
    }

 /** salida cruda partida en vista normal / pantalla completa (1049). */
    private val splitter = AltScreenSplitter()

 /** Rejilla de la pantalla completa mientras dura (`ESC[?1049h` … `?1049l`), o null. */
    @Volatile
    var screen: VtScreen? = null
        private set
    private var normalSize: Pair<Int, Int>? = null
    private var screenSize: Pair<Int, Int>? = null

    private val stripper = AnsiStripper(markers = true) { payload -> Osc7.parse(payload)?.let { cwd = it } }

 /** directorio actual según el último OSC 7 del shell, o null si no ha llegado ninguno. */
    @Volatile
    var cwd: String? = null
        private set

 /** cadena de predicción (LÓGICA primero, luego el historial compartido). */
    private val predictorChain = CompositeSessionPredictor(predictor, history)
    private val assembler = SessionLineAssembler()
    private val jobs = mutableListOf<Job>()

    var ended = false
        private set

    fun start() {
        jobs += scope.launch {
            try {
                session.output.collect { text ->
                    if (ended) return@collect
 // un fallo al procesar la salida (VT, rejilla, UI) NUNCA cierra la sesión:
 // antes acababa en finish() → close() → SIGHUP a nano/bash y «Linux stopped».
 // Se apunta en el registro local (`crashlog`) y se sigue con una rejilla limpia.
                    try {
                        if (processDispatcher != null) withContext(processDispatcher) { onText(text) }
                        else onText(text)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        recoverFromOutputError(t)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                finish()
            }
        }
        jobs += scope.launch {
            size.distinctUntilChanged().collect { (c, r) ->
                if (c > 0 && r > 0) {
                    assembler.cols = c
                    normalSize = c to r
                    if (screen == null) runCatching { session.resize(c, r) }
                }
            }
        }
        jobs += scope.launch {
            try {
                if (!session.isRunning.value) {
 // Por si open() devuelve la sesión un instante antes de arrancar.
                    withTimeoutOrNull(START_TIMEOUT_MS) { session.isRunning.first { it } }
                }
                if (session.isRunning.value) session.isRunning.first { !it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
 // Un StateFlow roto cuenta como sesión terminada.
            }
            finish()
        }
    }

 /**
 * true tras mandar al pty una flecha o un `\t` (readline puede haber cambiado la
 * línea y la local ya no la refleja): no se predice nada hasta el siguiente Intro o Ctrl-C.
 */
    @Volatile
    var predictionSuspended = false
        private set

 /** true si la heurística vio un prompt de contraseña (dura hasta Intro o Ctrl-C). */
    @Volatile
    private var passwordPrompt = false

 /**
 * la línea local es una contraseña. Orden: [LinuxProvider.echoEnabled], luego
 * [ShellSession.echoEnabled], y si ambos son null, la heurística del prompt. En este modo no
 * se predice, no se guarda en el historial y la UI la enmascara.
 */
    val passwordMode: Boolean
        get() {
            if (ended) return false
            val echo = runCatching { providerEcho() }.getOrNull()
                ?: runCatching { session.echoEnabled() }.getOrNull()
            return if (echo != null) !echo else passwordPrompt
        }

 /**
 * nano/ncurses, al recibir SIGWINCH, hace `endwin()` + `refresh()`: SALE de la pantalla
 * alternativa (`ESC[?1049l`) y vuelve a ENTRAR (`ESC[?1049h`), a veces en dos lecturas del pty
 * (captura real de nano 8.4 /nano.chunks). Antes, cada salida devolvía el pty al tamaño
 * de la vista normal y cada entrada al de la pantalla completa: dos SIGWINCH más, nano volvía a
 * salir y entrar… un bucle de redimensionados con la UI saltando entre la vista normal y la
 * pantalla completa (parpadeo, y montaje/desmontaje continuo de la entrada cruda y del teclado).
 * Ahora la salida queda PENDIENTE: si vuelve a entrar antes de que llegue texto visible (o de
 * [REENTER_GRACE_MS]), se sigue en la misma rejilla, sin tocar el tamaño del pty ni la UI.
 */
    private val altLock = Any()
    private var exitPending = false
    private val heldNormal = StringBuilder()
    private var exitGen = 0
 /** no se publica una rejilla en blanco (borrado antes de redibujar) salvo que dure [BLANK_HOLD_MS]. */
    private var blankSince = 0L
    private var lastPublishedBlank = true
    private var blankJob: Job? = null

 /** contexto mínimo de la TUI para el registro de fallos (sin texto de la pantalla). */
    @Volatile var lastTuiEvent: String = ""
        private set

    private fun onText(text: String) = synchronized(altLock) {
        var screenChanged = false
        for (part in splitter.feed(text)) when (part) {
            is AltScreenSplitter.Part.Normal -> {
                if (exitPending) {
                    heldNormal.append(part.text)
                    if (heldNormal.length > MAX_HELD || AltScreenSplitter.hasVisibleText(heldNormal)) finishExitLocked()
                } else normalText(part.text)
            }
            is AltScreenSplitter.Part.Alt -> { screen?.feed(part.text); screenChanged = true }
            AltScreenSplitter.Part.Enter -> {
                val s = screen
                if (exitPending && s != null) {
 // Vuelve a entrar (resize de nano): misma rejilla en blanco, mismo tamaño de pty.
                    exitPending = false
                    heldNormal.setLength(0)
                    s.reset()
                    tuiEvent("reenter ${s.cols}x${s.rows}")
                } else {
                    val (c, r) = screenSize ?: normalSize ?: (80 to 24)
                    screen = VtScreen(c, r)
                    if (screenSize != null) runCatching { session.resize(c, r) }
                    tuiEvent("enter ${c}x$r")
                }
                screenChanged = true
            }
            AltScreenSplitter.Part.Exit -> {
                if (screen != null) {
                    exitPending = true
                    val gen = ++exitGen
                    scope.launch {
                        kotlinx.coroutines.delay(REENTER_GRACE_MS)
                        synchronized(altLock) { if (exitPending && exitGen == gen) finishExitLocked() }
                    }
                }
                screenChanged = false
            }
        }
        if (screenChanged) screen?.let { publishLocked(it) }
    }

    private fun tuiEvent(e: String) {
        lastTuiEvent = e
        io.github.cyberdi3go.penguinshell.core.CrashLog.tuiEvent(e)
    }

    init {
        io.github.cyberdi3go.penguinshell.core.CrashLog.tuiState = {
            val s = screen
            if (s == null) "alt=off pendingExit=$exitPending"
            else "alt=on grid=${s.cols}x${s.rows} pendingExit=$exitPending lastCsi=${s.lastCsi.take(24)}"
        }
    }

    private fun normalText(text: String) {
        val chunk = assembler.feed(stripper.feed(text))
        if (isPasswordPrompt(chunk.current)) passwordPrompt = true
        sink.onOutput(chunk)
    }

 /** Salida real de la pantalla completa: tamaño normal al pty, la UI vuelve a la vista de líneas. */
    private fun finishExitLocked() {
        exitPending = false
        screen = null
        blankJob?.cancel(); blankJob = null
        lastPublishedBlank = true
        tuiEvent("exit")
        normalSize?.let { (c, r) -> runCatching { session.resize(c, r) } }
        sink.onScreen(null)
        if (heldNormal.isNotEmpty()) {
            val t = heldNormal.toString()
            heldNormal.setLength(0)
            normalText(t)
        }
    }

 /** Publica la rejilla, salvo un borrado intermedio (en blanco) que aún no ha durado [BLANK_HOLD_MS]. */
    private fun publishLocked(s: VtScreen) {
        val blank = s.isBlank()
        if (blank && !lastPublishedBlank) {
            val now = System.currentTimeMillis()
            if (blankSince == 0L) blankSince = now
            if (now - blankSince < BLANK_HOLD_MS) {
                if (blankJob == null) blankJob = scope.launch {
                    kotlinx.coroutines.delay(BLANK_HOLD_MS)
                    synchronized(altLock) {
                        blankJob = null
                        val cur = screen
                        if (cur === s && !exitPending) { blankSince = 0L; lastPublishedBlank = cur.isBlank(); sink.onScreen(cur.snapshot()) }
                    }
                }
                return
            }
        }
        blankSince = 0L
        blankJob?.cancel(); blankJob = null
        lastPublishedBlank = blank
        sink.onScreen(s.snapshot())
    }

 /**
 * tamaño medido por la vista de pantalla completa. Se aplica a la rejilla y
 * al pty mientras dura; al salir se vuelve al tamaño de la vista normal.
 */
    fun resizeScreen(cols: Int, rows: Int) = synchronized(altLock) {
        if (cols <= 0 || rows <= 0) return@synchronized
        screenSize = cols to rows
        val s = screen ?: return@synchronized
        if (s.cols == cols && s.rows == rows) return@synchronized
        s.resize(cols, rows)
        tuiEvent("resize ${cols}x$rows")
        runCatching { session.resize(cols, rows) }
        sink.onScreen(s.snapshot())
    }

 /** Manda texto al pty (si la sesión sigue viva). */
    fun send(text: String) {
        if (ended || text.isEmpty()) return
        updateSuspension(text)
        runCatching { session.write(text) }
    }

 /** Lo último que cuenta del texto enviado: Intro/Ctrl-C reactivan; flecha o `\t` después, suspenden. */
    private fun updateSuspension(text: String) {
        val reset = maxOf(text.lastIndexOf('\n'), text.lastIndexOf('\r'), text.lastIndexOf(INTERRUPT))
        if (reset >= 0) predictionSuspended = false
        val tail = if (reset >= 0) text.substring(reset + 1) else text
        if (tail.indexOf('\t') >= 0 || ARROWS.any { tail.contains(it) }) predictionSuspended = true
    }

 /**
 * sufijo en gris para [line] (primero LÓGICA, luego el historial), o null.
 * Puede llamarse fuera del hilo principal. Sin predicción con la sesión terminada o la línea vacía.
 */
    fun predict(line: String): String? =
        if (ended || predictionSuspended || passwordMode || screen != null) null else predictorChain.predict(line, cwd)

 /**
 * Tab o deslizar a la derecha con la línea local [line] y el sufijo que se ve en
 * gris ([suffix]). Si hay predicción, devuelve la línea completa para ponerla en local y NO manda
 * nada; si no (o con la predicción suspendida), manda `line + \t` al pty y devuelve null.
 */
    fun acceptOrTab(line: String, suffix: String?): String? {
        if (passwordMode) return line // contraseña: Tab no hace nada ni manda nada
        if (!predictionSuspended && !ended && CompositeSessionPredictor.isValidSuffix(suffix)) return line + suffix
        send(line + SessionKeys.TAB)
        return null
    }

 /**
 * estado del eco decidido por la pty (termios), no por el texto del prompt:
 * [LinuxProvider.echoEnabled], luego [ShellSession.echoEnabled]; null = no se sabe.
 */
    private fun echoNow(): Boolean? =
        runCatching { providerEcho() }.getOrNull() ?: runCatching { session.echoEnabled() }.getOrNull()

 /**
 * Intro: la línea pasa al historial de la sesión y se manda con `\n` al pty.
 * solo se guarda con el eco ENCENDIDO comprobado (fail-closed: null o apagado no guardan),
 * y nunca si la heurística del prompt vio una contraseña. Las de espacio inicial las descarta `record`.
 */
    fun enter(line: String) {
        if (ended) return
        if (io.github.cyberdi3go.penguinshell.core.HistoryRules.echoAllowsRecording(echoNow()) && !passwordPrompt) history.record(line)
        passwordPrompt = false
        send(line + SessionKeys.ENTER)
    }

 /**
 * Intro en modo oculto. [chars] (del `EditText`, nunca un `String`) va al
 * pty como bytes UTF-8 + `\n`; los bytes se ponen a cero al volver. No entra en el historial,
 * el predictivo ni ningún log; [chars] lo borra quien llama ([SecretInput.submit]).
 */
    fun sendSecret(chars: CharArray): Boolean {
        if (ended) return false
        val bytes = SecretInput.utf8(chars, newline = true)
        return try {
            runCatching { writeSecretBytes(bytes) }.getOrDefault(false)
        } finally {
            SecretInput.wipe(bytes)
            passwordPrompt = false
            predictionSuspended = false
        }
    }

 /**
 * PENDIENTE (LÓGICA): `ShellSession` solo tiene `write(String)`. Hasta que haya una escritura de
 * bytes en `api/`, esto crea un `String` temporal (no se guarda ni se registra), así que aún no
 * cumple «la contraseña nunca pasa a String». Es el único punto que hay que cambiar.
 */
    private fun writeSecretBytes(bytes: ByteArray): Boolean {
        runCatching { session.writeBytes(bytes) }.getOrElse { return false }
        return true
    }

 /**
 * Ctrl-C. La línea local se descarta (la UI la vacía; no se manda lo escrito) y
 * solo va 0x03 al pty. Reactiva la predicción.
 */
    fun interrupt() {
        passwordPrompt = false
        send(INTERRUPT.toString())
    }

    private val emergency = EmergencyBack()

 /**
 * «Atrás» en pantalla completa. 1.ª = Ctrl+C; 2.ª (< 2 s) = SIGTERM y 3.ª = SIGKILL al grupo
 * en primer plano (nunca a toda la sesión). Devuelve el aviso discreto para la UI.
 */
    fun emergencyBack(now: Long = System.currentTimeMillis()): String {
        if (ended) return EmergencyBack.NOTICE_NONE
        return when (emergency.press(now)) {
            EmergencyBack.Step.INTERRUPT -> { interrupt(); EmergencyBack.NOTICE_INTERRUPT }
            EmergencyBack.Step.TERMINATE ->
                if (runCatching { session.signalForeground(EmergencyBack.SIGTERM) }.getOrDefault(false)) EmergencyBack.NOTICE_TERMINATE
                else EmergencyBack.NOTICE_NONE
            EmergencyBack.Step.KILL ->
                if (runCatching { session.signalForeground(EmergencyBack.SIGKILL) }.getOrDefault(false)) EmergencyBack.NOTICE_KILL
                else EmergencyBack.NOTICE_NONE
        }
    }

 /** registra el fallo (sin datos personales) y rehace la pantalla completa sin tocar el pty. */
    private var recoveredErrors = 0

    private fun recoverFromOutputError(t: Throwable) {
 // Como mucho 3 entradas por sesión: un fallo que se repite en cada trozo no llena el disco.
        if (recoveredErrors++ < 3) runCatching { io.github.cyberdi3go.penguinshell.core.CrashLog.record("pty-output (recovered)", t) }
        runCatching {
            synchronized(altLock) {
                val s = screen
                if (s != null) {
                    s.reset()
                    tuiEvent("recovered ${t.javaClass.simpleName}")
                    sink.onScreen(s.snapshot())
                }
            }
        }
    }

 /** Termina el modo sesión (llamado al pasar isRunning a false, o desde la UI al cerrarse). */
    fun finish() {
        if (ended) return
        ended = true
        synchronized(altLock) { exitPending = false; heldNormal.setLength(0); blankJob?.cancel() }
        jobs.forEach { it.cancel() }
        jobs.clear()
        runCatching { session.close() }
        stripper.reset()
        sink.onEnded(assembler.flush())
    }

    companion object {
        const val START_TIMEOUT_MS = 5_000L
 /** espera para distinguir «salir y volver a entrar» (resize de nano) de una salida real. */
        const val REENTER_GRACE_MS = 250L
 /** tope de espera de una pantalla en blanco antes de publicarla. */
        const val BLANK_HOLD_MS = 120L
        private const val MAX_HELD = 4096
        const val INTERRUPT = '\u0003'

 /** Final de la salida que pide una contraseña (sin distinguir mayúsculas). */
        private val PASSWORD_PROMPT = Regex(
            "(password for [^:\\n]{1,64}:|contraseña para [^:\\n]{1,64}:|password:|contraseña:)\\s*$",
            RegexOption.IGNORE_CASE,
        )

 /** heurística de respaldo: ¿la línea en curso es un prompt de contraseña? */
        fun isPasswordPrompt(current: String): Boolean =
            current.length <= 256 && PASSWORD_PROMPT.containsMatchIn(current)
 /** Flechas en modo normal (CSI) y en modo aplicación (SS3). */
        private val ARROWS = listOf(
            SessionKeys.UP, SessionKeys.DOWN, SessionKeys.RIGHT, SessionKeys.LEFT,
            "\u001BOA", "\u001BOB", "\u001BOC", "\u001BOD",
        )
    }
}
