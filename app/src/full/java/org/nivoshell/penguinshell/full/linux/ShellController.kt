/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.api.LinuxEvent
import org.nivoshell.penguinshell.api.LinuxPhase
import org.nivoshell.penguinshell.api.LinuxShellState
import org.nivoshell.penguinshell.api.LinuxStopReason
import org.nivoshell.penguinshell.core.EchoLine
import org.nivoshell.penguinshell.core.IdlePolicy
import org.nivoshell.penguinshell.core.LineRouter
import org.nivoshell.penguinshell.core.MarkFilter
import org.nivoshell.penguinshell.core.Nonce
import org.nivoshell.penguinshell.core.PromptFormat
import org.nivoshell.penguinshell.core.TabCompletion
import java.security.SecureRandom
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** El proceso proot+bash visto desde el controlador (en tests, un falso). */
interface RawShell {
 /** pid de proot (o -1 si no se sabe). */
    val pid: Int
    fun write(text: String)
 /** La implementación copia y pone a cero su copia; quien llama pone a cero la suya. */
    fun writeBytes(bytes: ByteArray)
    fun echoEnabled(): Boolean?
    fun resize(cols: Int, rows: Int)
 /** señal solo al grupo en primer plano (ver [ForegroundSignal]). */
    fun signalForeground(sig: Int): Boolean = false
 /** SIGHUP al grupo y, si no basta, SIGKILL. */
    fun close()
}

/** /proc visto desde el controlador (en Android, [ProcScan] con el UID y el pid de la app). */
interface ProcProbe {
    fun userBash(prootPid: Int): Int?
    fun extraProcesses(known: Set<Int>): Int
    fun rootShell(userBash: Int): List<Int>?
}

/**
 * la sesión única y persistente de bash bajo demanda.
 *
 * - Al arrancar escribe por el PTY la línea oculta con el nonce de usuario ([ShellScripts.init]);
 * todo se oculta hasta la primera marca válida. Las marcas solo informan (libre, cwd, código);
 * nada que salga de Linux ejecuta órdenes del launcher.
 * - Root: la marca de root (con OTRO nonce) se inyecta SOLO tras un `sudo -i` que vino del
 * reparto ([submit] con rootSwitch), en los 30 s siguientes, con el eco ya encendido (contraseña
 * aceptada) y si /proc confirma que el primer plano del PTY es bash hija de sudo hija de nuestra
 * bash. Un prompt de root impreso por cualquier programa no provoca nada. Al volver al usuario
 * el nonce de root se pone a cero y se exige otra vez el de usuario.
 * - Inactividad: se para si la shell activa está libre con marca válida, sin teclear, sin nada a
 * medias y sin ningún otro proceso vivo de nuestro UID ([IdlePolicy]). Parada: `exit` oculto
 * (dos con root) y, si no acaba en 3 s, SIGHUP/SIGKILL.
 */
class ShellController(
    private val raw: RawShell,
    private val probe: ProcProbe,
    private val prefs: LinuxPrefs,
    private val userName: String,
    private val host: () -> String,
 /** ¿Existe esta ruta del invitado como carpeta? (cwd guardado; si no, `~`). */
    private val guestDirExists: (String) -> Boolean,
    private val listener: Listener,
    private val clock: () -> Long = System::currentTimeMillis,
    private val random: SecureRandom = SecureRandom(),
) : ChannelSession() {

    interface Listener {
        fun onState(state: LinuxShellState) {}
        fun onEvent(event: LinuxEvent) {}
 /** La primera vez que la shell queda libre (oferta de paquetes, etc.). */
        fun onFirstFree(controller: ShellController) {}
 /** Una orden de apt/dpkg terminó: hay que rehacer la caché del PATH. */
        fun onPackagesChanged() {}
        fun onEnded(controller: ShellController) {}
    }

    private enum class Who { USER, ROOT }

    private val lock = Any()
    private val filter = MarkFilter()
    private val userNonce: Nonce = Nonce.create(random)
    private var rootNonce: Nonce? = null

    private var phase = LinuxPhase.STARTING
    private var root = false
    private var cwd: String? = null
    private var lastExit: Int? = null
    private var hidden = false
    private var hiddenSince = 0L
 /** (orden, cambio a root, ¿la pinta LinuxEvent.QueuedRun?): lo encolado ARRANCANDO sí; lo encolado con una consulta TAB en curso ya lo pintó la UI al teclearlo. */
    private val queue = ArrayDeque<Triple<String, Boolean, Boolean>>()
    private var rootPendingUntil = 0L
    private var rootChain: List<Int> = emptyList()
    private var userBashPid: Int? = null
    private var completion: CompletableFuture<List<String>>? = null
    private var packagesChanged = false
    private var startedAt = 0L
    private var slowAnnounced = false
    private var firstFree = true
    private var stopReason: LinuxStopReason? = null
    private var stopAt = 0L
    private var lastActivity = 0L
    private var lastTyping = Long.MIN_VALUE / 2
    private var lastIdleCheck = 0L
    @Volatile private var ended = false
 /** la shell de usuario avisó con su trap EXIT (marca `x` con nonce): salida pedida. */
    private var cleanExit = false
 /** la orden en marcha puede pedir una contraseña (se limpia con la marca válida). */
    private var secretRisk = false
 /** [start] ya escribió la línea de arranque (antes, todo se encola). */
    private var started = false
 /** último tamaño pedido por la UI (se aplica al arrancar y en cada cambio). */
    private var size: Pair<Int, Int>? = null
 /** estado de la instalación de paquetes que precede a esta shell. */
    private var install: org.nivoshell.penguinshell.api.PackageInstall = org.nivoshell.penguinshell.api.PackageInstall.Idle
 /** Orden escrita por [doWrite]: su eco (readline) no se repite en pantalla, ya la pinta la UI con el prompt. */
    private var echoExpect: String? = null
 /** -d: teclas crudas escritas a readline con la shell libre y sin Intro (puede haber texto pendiente). */
    private var rawDirty = false
 /**
 * -d: `sudo -i` deja ver el prompt propio de root (`-bash-5.2# `) antes de que llegue la línea de arranque
 * oculta; con la marca válida de root se borra esa línea viva (`\r ESC[K`) para que no quede suelta en pantalla.
 */
    private var eraseAtRootMark = false
    private val echoBuf = StringBuilder()
    private var replay: ReadlineReplay? = null

    private fun finishReplay() {
        val remaining = replay?.pending().orEmpty()
        replay = null
        if (!hidden && remaining.isNotEmpty()) put(remaining)
    }

    val home: String get() = LinuxUser.home(userName)

 // ------------------------------------------------------------ ciclo de vida

 /**
 * la sesión existe y está ARRANCANDO antes de que haya proot (reparación
 * e instalación de paquetes van primero). Lo que se teclea se encola; nada va a ningún proceso.
 */
    fun prestart() {
        synchronized(lock) {
            if (ended || started) return
            setRunning(true)
            if (startedAt == 0L) { startedAt = clock(); lastActivity = startedAt }
            phase = LinuxPhase.STARTING
            publish()
        }
    }

 /** lo publica [FullLinux] mientras corre la instalación previa al arranque. */
    fun setPackageInstall(state: org.nivoshell.penguinshell.api.PackageInstall) =
        synchronized(lock) { install = state; publish() }

 /**
 * el arranque falló antes de bash (reparación con código 3, proot, instalación...). Se
 * enseña [message], la cola se descarta (diciéndolo) y la sesión termina como fallo real.
 */
    fun startFailed(message: String) {
        synchronized(lock) {
            if (ended) return
            val n = queue.size
            queue.clear()
            put(message.trimEnd('\n') + "\n")
            if (n > 0) put("linux: órdenes en cola descartadas: $n.\n")
        }
        onExit(-1, null)
    }

 /** Escribe la línea de arranque (nonce de usuario y cwd guardado). La salida queda oculta hasta la marca. */
    fun start() {
        synchronized(lock) {
            if (ended) return
            setRunning(true)
            started = true
            if (startedAt == 0L) startedAt = clock()
            lastActivity = clock()
            size?.let { (c, r) -> runCatching { raw.resize(c, r) } }
            val saved = prefs.cwd
            val dir = saved?.takeIf { runCatching { guestDirExists(it) }.getOrDefault(false) } ?: home
            val b64 = java.util.Base64.getEncoder().encodeToString(dir.toByteArray(Charsets.UTF_8))
            hide()
            val line = ShellScripts.init(userNonce, b64)
            try { raw.writeBytes(line) } finally { line.fill(0) }
            publish()
        }
    }

 /** Aviso del launcher (no de Linux) en la salida de la sesión, p. ej. la base de dpkg dañada. */
    fun notice(text: String) = synchronized(lock) { if (!ended) put(text.trimEnd('\n') + "\n") }

 /** Lo llama el planificador cada ~500 ms. */
    fun tick() {
        var event: LinuxEvent? = null
        synchronized(lock) {
            if (ended) return
            val now = clock()
            if (hidden && now - hiddenSince > (if (phase == LinuxPhase.STARTING) START_TIMEOUT_MS else HIDDEN_TIMEOUT_MS)) {
 // parando, la salida sigue oculta (eco del exit, «logout») hasta el final.
                hidden = stopReason != null
                hiddenSince = now
                if (phase == LinuxPhase.STARTING || phase == LinuxPhase.FREE) phase = LinuxPhase.BUSY
                completion?.complete(emptyList()); completion = null
                publish()
            }
            if (phase == LinuxPhase.STARTING && !slowAnnounced && now - startedAt > 1_000) {
                slowAnnounced = true; event = LinuxEvent.StartingSlow
            }
            if (rootPendingUntil != 0L) {
                if (now > rootPendingUntil || root) rootPendingUntil = 0L
                else if (!hidden && (raw.echoEnabled() != false || !askingPassword())) tryInjectRoot()
            }
            if (stopReason != null && stopAt != 0L && now - stopAt > STOP_GRACE_MS) {
                stopAt = 0L
                runCatching { raw.close() }
            }
            if (stopReason == null && now - lastIdleCheck >= IDLE_CHECK_MS) {
                lastIdleCheck = now
                if (idleDecision(now)) beginStop(LinuxStopReason.IDLE)
            }
        }
        event?.let { listener.onEvent(it) }
    }

    private fun idleDecision(now: Long): Boolean {
        val free = phase == LinuxPhase.FREE && !hidden
        val pending = rootPendingUntil != 0L || completion != null || queue.isNotEmpty()
        if (!free || pending) return false
        if (!IdlePolicy.shouldStop(IdlePolicy.Snapshot(now, lastActivity, lastTyping, prefs.idleMinutes, true, 0))) return false
        val extra = runCatching { probe.extraProcesses(known()) }.getOrDefault(Int.MAX_VALUE)
        return IdlePolicy.shouldStop(IdlePolicy.Snapshot(now, lastActivity, lastTyping, prefs.idleMinutes, free, extra, pending))
    }

    private fun known(): Set<Int> = buildSet {
        if (raw.pid > 0) add(raw.pid)
        userBashPid?.let { add(it) }
        if (root) addAll(rootChain)
    }

    private fun beginStop(reason: LinuxStopReason) {
        if (stopReason != null) return
        stopReason = reason
        stopAt = clock()
        phase = LinuxPhase.STOPPING
 // el eco de « exit» y el «logout» de bash no deben verse en la terminal: salida oculta hasta el final.
        hide()
        repeat(if (root) 2 else 1) { raw.write(ShellScripts.EXIT) }
        publish()
    }

 /** Parada limpia pedida por el usuario. Con una orden en marcha no se escribe `exit` en ella: SIGHUP. */
    fun stop(reason: LinuxStopReason = LinuxStopReason.CLOSED) {
        synchronized(lock) {
            if (ended) return
            if (phase == LinuxPhase.FREE && !hidden) beginStop(reason)
            else { stopReason = stopReason ?: reason; phase = LinuxPhase.STOPPING; publish(); runCatching { raw.close() } }
        }
    }

    override fun close() = stop(LinuxStopReason.CLOSED)

    override fun signalForeground(sig: Int): Boolean = runCatching { raw.signalForeground(sig) }.getOrDefault(false)

 /** El proceso terminó (lo llama la sesión de proot). [message]: diagnóstico de un final inesperado. */
    fun onExit(code: Int, message: String? = null) {
        val reason: LinuxStopReason
        synchronized(lock) {
            if (ended) return
            ended = true
 // `exit`/`logout`/Ctrl+D en un prompt válido = salida pedida, dé igual $?.
            reason = stopReason ?: if (cleanExit || code == 0) LinuxStopReason.EXIT else LinuxStopReason.CRASHED
            val dropped = queue.size
            queue.clear()
            userNonce.wipe(); rootNonce?.wipe(); rootNonce = null
            completion?.complete(emptyList()); completion = null
            finishReplay()
            val rest = filter.flush()
            if (!hidden && rest.isNotEmpty()) put(rest)
            if (message != null && stopReason == null && !cleanExit) put(message)
            if (dropped > 0) put("linux: órdenes en cola descartadas: $dropped.\n")
            phase = LinuxPhase.STOPPED; root = false; cwd = null
            publish()
        }
 // Con salida pedida no se pasa el código: la UI dice solo «Linux stopped.».
        listener.onEvent(LinuxEvent.Stopped(reason, if (reason == LinuxStopReason.CRASHED) code else null))
        setRunning(false)
        listener.onEnded(this)
    }

 // ------------------------------------------------------------ salida

    /**
     * Bash puede escribir su prompt (`bash-5.2$ `) antes de que [start] mande la línea oculta.
     * Esa salida no es de ninguna orden: se descarta igual que la que llega hasta la primera marca.
     */
    fun onRaw(text: String) {
        val events = ArrayList<() -> Unit>()
        synchronized(lock) {
            if (ended) return
            val pieces = filter.feed(text) { n ->
                when {
                    userNonce.matches(n) -> Who.USER
                    rootNonce?.matches(n) == true -> Who.ROOT
                    else -> null
                }
            }
            for (p in pieces) when (p) {
                is MarkFilter.Piece.Text -> { noteTail(p.text); if (started && !hidden) put(filterEcho(p.text)) }
                is MarkFilter.Piece.Prompt -> onPrompt(p.who as Who, p.exitCode, p.cwd, events)
                is MarkFilter.Piece.Exit -> if (p.who == Who.USER && !root) {
                    cleanExit = true
                    if (stopReason == null) { stopReason = LinuxStopReason.EXIT; phase = LinuxPhase.STOPPING; publish() }
                }
                is MarkFilter.Piece.Completion -> {
                    val active = if (root) Who.ROOT else Who.USER
                    if (p.who == active) { completion?.complete(p.candidates); completion = null }
                }
            }
        }
        events.forEach { it() }
    }

    private fun onPrompt(who: Who, exit: Int?, dir: String?, events: MutableList<() -> Unit>) {
        finishReplay()
        if (echoBuf.isNotEmpty() && !hidden) put(echoBuf.toString())
        echoBuf.setLength(0); echoExpect = null
        if (who == Who.USER) {
            if (rootNonce != null || root) { rootNonce?.wipe(); rootNonce = null; root = false; rootChain = emptyList() }
            rootPendingUntil = 0L
            if (userBashPid == null && raw.pid > 0) userBashPid = runCatching { probe.userBash(raw.pid) }.getOrNull()
            if (dir != null && LinuxPrefs.validPath(dir)) runCatching { prefs.cwd = dir }
        } else {
            if (rootNonce == null) return
            root = true
            if (eraseAtRootMark) put("\r\u001b[K")
        }
        eraseAtRootMark = false
        // Bash can refuse a typed `exit` (stopped jobs, two arguments). A new prompt says that it stays:
        // without this the terminal looked alive and dropped every command from then on.
        if (stopReason == LinuxStopReason.EXIT && stopAt == 0L && !cleanExit) stopReason = null
        if (!hidden) closeOpenLine() else openLine.setLength(0)
        hidden = false
        secretRisk = false
        cwd = dir?.takeIf { LinuxPrefs.validPath(it) } ?: cwd
        lastExit = exit
        lastActivity = clock()
        if (stopReason == null) phase = LinuxPhase.FREE
        if (packagesChanged) { packagesChanged = false; events += { listener.onPackagesChanged() } }
        if (firstFree && who == Who.USER) {
            firstFree = false
            events += { listener.onEvent(LinuxEvent.Started) }
            events += { listener.onFirstFree(this) }
        }
        if (stopReason == null) queue.removeFirstOrNull()?.let { (c, r, ui) ->
            if (ui) events += { listener.onEvent(LinuxEvent.QueuedRun(c)) }
            doWrite(c, r)
        }
        publish()
    }

 // ------------------------------------------------------------ entrada

 /**
 * Orden tecleada por el usuario y repartida a Linux por [LineRouter]. Con la shell libre se
 * escribe ya; arrancando o con una consulta oculta en curso, se encola; con una orden en marcha
 * va a su stdin (sin preparar root).
 */
    fun submit(command: String, rootSwitch: Boolean = false) {
        synchronized(lock) {
            if (ended || stopReason != null) return
            lastActivity = clock(); lastTyping = lastActivity
            when {
                phase == LinuxPhase.STARTING || hidden || !started -> {
 // cola con tope; sin eco en ningún sitio hasta la marca válida.
                    if (queue.size >= MAX_QUEUE || command.length > MAX_QUEUED_CHARS) put("linux: demasiadas órdenes mientras arranca; se descarta '${command.take(40).filter { it >= ' ' }}'.\n")
                    else queue.addLast(Triple(command, rootSwitch, phase == LinuxPhase.STARTING || !started))
                    publish()
                }
                phase == LinuxPhase.FREE -> doWrite(command, rootSwitch)
                else -> raw.write(command + "\n")
            }
        }
    }

    private fun doWrite(command: String, rootSwitch: Boolean) {
        echoExpect = command; echoBuf.setLength(0)
        secretRisk = asksSecret(command)
 // -d (§24.9): si hubo teclas crudas sin Intro (flechas, retroceso, Ctrl+W…), readline puede tener
 // texto que la app no ve y el Intro ejecutaría `lsgrok`. `End` + Ctrl+U vacía la línea entera (también
 // cierra una búsqueda Ctrl+R) y va en la MISMA escritura que la orden; la UI borra su copia local.
        if (rawDirty) {
            rawDirty = false
            put("\r\u001b[K")
            raw.write("\u0005\u0015" + command + "\n")
        } else raw.write(command + "\n")
        phase = LinuxPhase.BUSY
        lastActivity = clock()
        if (rootSwitch && !root && command.trim() == LineRouter.ROOT_COMMAND) rootPendingUntil = clock() + ROOT_WINDOW_MS
        if (PathCache.changesPackages(command)) packagesChanged = true
        val first = command.trim().substringBefore(' ')
        if (!root && (first == "exit" || first == "logout")) stopReason = LinuxStopReason.EXIT
        publish()
    }

    private fun tryInjectRoot() {
        val b = userBashPid ?: runCatching { probe.userBash(raw.pid) }.getOrNull()?.also { userBashPid = it } ?: return
        val chain = runCatching { probe.rootShell(b) }.getOrNull() ?: return
        rootPendingUntil = 0L
        rootNonce?.wipe()
        val n = Nonce.create(random)
        rootNonce = n
        rootChain = chain
        hide()
        eraseAtRootMark = true
        val line = ShellScripts.init(n, null)
        try { raw.writeBytes(line) } finally { line.fill(0) }
    }

 /** Quita la primera línea de salida si es el eco de [echoExpect]. */
    private fun filterEcho(text: String): String {
        replay?.let { active ->
            val output = active.feed(text)
            if (active.done) replay = null
            return output
        }
        val exp = echoExpect ?: return text
        val nl = text.indexOf('\n')
        if (nl < 0) {
            echoBuf.append(text)
            if (echoBuf.length <= 8192) return ""
            val t = echoBuf.toString(); echoBuf.setLength(0); echoExpect = null
            return t
        }
        echoBuf.append(text, 0, nl + 1)
        val line = echoBuf.toString()
        echoBuf.setLength(0); echoExpect = null
        val rest = text.substring(nl + 1)
        // A queued line may arrive after PROMPT_COMMAND but before readline disables
        // TTY echo. Only that literal first echo can be followed by a second, framed echo.
        val plain = EchoLine.view(line.removeSuffix("\n"), size?.first ?: DEFAULT_COLS)
        if (plain != exp.trim()) return line + rest
        if (exp.length !in 1..4096 || line != exp + "\r\n" || exp.any { it < ' ' }) return rest
        val candidate = ReadlineReplay(exp)
        val output = candidate.feed(rest)
        if (!candidate.done) replay = candidate
        return output
    }

 /**
 * -d: con `sudo -i` el eco del termios sigue apagado cuando la shell de root ya espera en su prompt
 * (readline lo apaga), así que «eco apagado» no basta para saber si sudo aún pide la contraseña: se mira
 * también si lo último que salió es esa petición. Solo así la línea de arranque de root llega a escribirse.
 */
    private val tail = StringBuilder()
    private fun noteTail(text: String) {
        tail.append(CSI.replace(text, "").replace("\r", ""))
        if (tail.length > 256) tail.delete(0, tail.length - 256)
    }
    private fun askingPassword(): Boolean = PASSWORD_TAIL.containsMatchIn(tail)
    private fun askingChoice(): Boolean = CHOICE_TAIL.containsMatchIn(tail) && raw.echoEnabled() == true

 /** Línea en curso (lo emitido desde el último salto de línea): para cerrarla con la marca de prompt. */
    private val openLine = StringBuilder()

    private fun put(text: String) {
        val nl = text.lastIndexOf('\n')
        if (nl >= 0) openLine.setLength(0)
        openLine.append(if (nl >= 0) text.substring(nl + 1) else text)
        if (openLine.length > 4096) openLine.delete(0, openLine.length - 4096)
        emit(text)
    }

 /**
 * -d: la orden terminó dejando una línea sin cerrar (típico: `^C` del kernel tras Ctrl+C, o `printf abc`).
 * bash con `PS1=` no escribe salto de línea y el resto quedaría pegado a la salida de la orden siguiente
 * (`^C` + `x` → `xC`). Con la marca válida se cierra esa línea UNA vez; si no hay nada visible, no se añade nada.
 */
    private fun closeOpenLine() {
        val pending = EchoLine.view(openLine.toString(), size?.first ?: DEFAULT_COLS)
        openLine.setLength(0)
        if (pending.isNotEmpty()) emit("\r\n")
    }

    private fun hide() { hidden = true; hiddenSince = clock() }

 /** Teclas crudas de la UI (stdin, Ctrl+C, flechas). Un Intro con la shell libre la pone ocupada. */
    override fun write(text: String) {
        if (text.isEmpty()) return
        synchronized(lock) {
            if (ended) return
            lastActivity = clock(); lastTyping = lastActivity
 // Ctrl+C vacía la cola de arranque.
            if (text.indexOf('\u0003') >= 0 && queue.isNotEmpty()) { queue.clear(); publish() }
 // Arrancando: nada crudo llega a bash (ni eco suelto); una línea completa se encola.
            if (!started || phase == LinuxPhase.STARTING) {
                val line = text.substringBefore('\r').substringBefore('\n')
                if (line.length < text.length && line.isNotBlank() && line.none { it < ' ' && it != '\t' }) {
                    if (queue.size < MAX_QUEUE && line.length <= MAX_QUEUED_CHARS) queue.addLast(Triple(line, false, true))
                    publish()
                }
                return
            }
            if (phase == LinuxPhase.FREE && !hidden) {
                if (text.contains('\n') || text.contains('\r')) {
                    secretRisk = asksSecret(text.substringBefore('\r').substringBefore('\n'))
                    phase = LinuxPhase.BUSY; rawDirty = false; publish()
                } else rawDirty = text.indexOf('\u0003') < 0
            }
            raw.write(text)
        }
    }

    override fun writeBytes(bytes: ByteArray) {
        synchronized(lock) {
            lastActivity = clock(); lastTyping = lastActivity
 // Arrancando no hay a quién dárselo (p. ej. una contraseña): se descarta, nunca se encola.
            if (ended || !started || phase == LinuxPhase.STARTING) return
        }
        raw.writeBytes(bytes)
    }

    fun noteTyping() = synchronized(lock) { lastTyping = clock() }

 /**
 * eco EFECTIVO para la UI y el historial. Con bash libre en su prompt, readline
 * apaga ECHO del termios mientras espera la línea (comprobado con una pty real: `-echo` en el prompt
 * inactivo, `echo` mientras corre un programa); eso NO es una contraseña. Con la sesión libre y
 * validada por nonce la línea se escribe a bash con eco efectivo; en cualquier otra fase manda el
 * termios real (`sudo`/`su`/`ssh` lo apagan) y null (no se sabe) sigue siendo null.
 */
    override fun echoEnabled(): Boolean? = synchronized(lock) {
        when {
            phase == LinuxPhase.FREE && !hidden -> true
 // tras `sudo`/`su`/`passwd`… y hasta la siguiente marca válida, lo tecleado
 // por adelantado puede ser una contraseña aunque el programa aún no haya quitado el eco.
            // Una pregunta con eco («¿Desea continuar? [S/n]») se contesta a la vista.
            secretRisk && !askingChoice() -> false
            else -> null
        }
    } ?: raw.echoEnabled()
 /** idempotente, nunca 0; antes de arrancar se guarda y se aplica en [start]. */
    override fun resize(cols: Int, rows: Int) {
        if (cols <= 0 || rows <= 0) return
        val c = cols.coerceIn(MIN_COLS, MAX_COLS); val r = rows.coerceIn(MIN_ROWS, MAX_ROWS)
        synchronized(lock) {
            if (size == c to r) return
            size = c to r
            if (!started || ended) return
        }
        runCatching { raw.resize(c, r) }
    }

 /** Último tamaño pedido (cols, filas) o null. */
    val terminalSize: Pair<Int, Int>? get() = synchronized(lock) { size }

 // ------------------------------------------------------------ TAB

 /**
 * Consulta oculta a la completion de bash. null si bash no está libre o la línea no es segura
 * ([TabCompletion.safeForBash]): entonces no se manda NADA a bash.
 */
    fun completeWords(line: String, timeoutMs: Long = COMPLETION_TIMEOUT_MS): List<String>? {
        if (!TabCompletion.safeForBash(line)) return null
        val deadline = clock() + timeoutMs
        val f = beginQuery(timeoutMs) { ShellScripts.completionQuery(TabCompletion.encode(line)) } ?: return null
        return try {
            TabCompletion.fromBash(line, f.get((deadline - clock()).coerceAtLeast(1), TimeUnit.MILLISECONDS), emptyList())
        } catch (_: Throwable) {
            synchronized(lock) { if (completion === f) completion = null }
            null
        }
    }

 /**
 * Empieza una consulta oculta (TAB). Si hay otra en curso (la marca `p` que la cierra aún no llegó), ESPERA a que
 * termine, dentro de [timeoutMs]/[COMPLETION_TIMEOUT_MS], en vez de devolver null: un doble TAB rápido funciona.
 * null = shell no libre (ocupada, parada, terminando) o la anterior no acabó a tiempo.
 */
    private fun beginQuery(timeoutMs: Long = COMPLETION_TIMEOUT_MS, query: () -> String): CompletableFuture<List<String>>? {
        val deadline = clock() + timeoutMs
        while (true) {
            synchronized(lock) {
                if (ended || phase != LinuxPhase.FREE || stopReason != null) return null
                if (!hidden && completion == null) {
                    val f = CompletableFuture<List<String>>()
                    completion = f
                    lastActivity = clock(); lastTyping = lastActivity
                    hide()
                    val q = query()
                    if (rawDirty) { rawDirty = false; put("\r\u001b[K"); raw.write("\u0005\u0015$q") } else raw.write(q)
                    return f
                }
            }
            if (clock() >= deadline) return null
            Thread.sleep(5)
        }
    }

 /**
 * -d (§24.9): TAB de la UI con bash libre ([org.nivoshell.penguinshell.api.LinuxProvider.complete]).
 * Consulta oculta ENTRE MARCAS: ` __tl_k c|f <palabra literal en base64>` (compgen -c / compgen -f; el dato
 * nunca se evalúa), sin eco (la salida queda oculta hasta la marca), sin historial (espacio inicial) y sin
 * dejar nada en readline (si había teclas crudas pendientes se vacía la línea en la misma escritura). null =
 * no hay shell libre, la palabra no se puede completar con seguridad o bash no contestó a tiempo.
 */
    fun complete(line: String, cursor: Int, timeoutMs: Long = COMPLETION_TIMEOUT_MS): org.nivoshell.penguinshell.api.Completion? {
        val t = org.nivoshell.penguinshell.core.WordCompletion.target(line, cursor) ?: return null
        if (t.kind == org.nivoshell.penguinshell.api.Completion.Kind.COMMAND && t.literal.isEmpty()) {
            val end = clock() + timeoutMs
            while (clock() < end && queryPending) Thread.sleep(5)
            return if (isFree) org.nivoshell.penguinshell.core.WordCompletion.build(t, emptyList()) else null
        }
        val names = complete(t.literal, t.kind, timeoutMs) ?: return null
        return org.nivoshell.penguinshell.core.WordCompletion.build(t, names)
    }

 /**
 * completion programable con la línea entera (`__tl_k l <línea en base64>`). La línea solo viaja en base64 y
 * solo si es segura ([TabCompletion.safeForBash]); bash la decodifica a COMP_WORDS y nunca la evalúa. Como [complete]:
 * espera a la marca de prompt y deja la línea intacta si no hay respuesta a tiempo.
 */
    fun completeLine(line: String, timeoutMs: Long = LINE_COMPLETION_TIMEOUT_MS): List<String>? {
        if (!TabCompletion.safeForBash(line) || line.length > org.nivoshell.penguinshell.core.WordCompletion.MAX_WORD) return null
        val deadline = clock() + timeoutMs
        val f = beginQuery(timeoutMs) { ShellScripts.keyQuery('l', TabCompletion.encode(line)) } ?: return null
        return try {
            val names = f.get((deadline - clock()).coerceAtLeast(1), TimeUnit.MILLISECONDS)
            val end = clock() + 1_000
            while (clock() < end && queryPending) Thread.sleep(5)
            names
        } catch (_: Throwable) {
            synchronized(lock) { if (completion === f) completion = null }
            null
        }
    }

 /**
 * -d (§24.9): la API mínima. [word] es un DATO (cualquier texto, ya sin escapes ni comillas): viaja en
 * base64 y bash lo pasa tras `--` a `compgen -c` ([org.nivoshell.penguinshell.api.Completion.Kind.COMMAND]) o
 * `compgen -f` (PATH), nunca se evalúa. Devuelve los nombres SIN escapar (carpetas con `/`, `~` conservado), hasta
 * [org.nivoshell.penguinshell.api.Completion.MAX] − 1 más [org.nivoshell.penguinshell.core.WordCompletion.TRUNCATED]
 * si había más. null = no hay shell libre, palabra demasiado larga o sin respuesta en [timeoutMs].
 */
    fun complete(word: String, kind: org.nivoshell.penguinshell.api.Completion.Kind, timeoutMs: Long = COMPLETION_TIMEOUT_MS): List<String>? {
        if (word.length > org.nivoshell.penguinshell.core.WordCompletion.MAX_WORD) return null
        val k = if (kind == org.nivoshell.penguinshell.api.Completion.Kind.COMMAND) 'c' else 'f'
        val deadline = clock() + timeoutMs
        val f = beginQuery(timeoutMs) { ShellScripts.keyQuery(k, TabCompletion.encode(word)) } ?: return null
        return try {
            val names = f.get((deadline - clock()).coerceAtLeast(1), TimeUnit.MILLISECONDS)
 // La marca de prompt que cierra la consulta llega justo después: se espera (≤ 1 s) a que bash vuelva a
 // estar libre para que el siguiente TAB o la siguiente orden no encuentren la shell «ocupada».
            val end = clock() + 1_000
            while (clock() < end && queryPending) Thread.sleep(5)
            names
        } catch (_: Throwable) {
            synchronized(lock) { if (completion === f) completion = null }
            null
        }
    }

 // ------------------------------------------------------------ estado

    val state: LinuxShellState get() = synchronized(lock) { snapshot() }
 /** Consulta oculta en curso: falta la marca `p` que la cierra. */
    private val queryPending: Boolean get() = synchronized(lock) { !ended && hidden && phase == LinuxPhase.FREE }
    val isFree: Boolean get() = synchronized(lock) { phase == LinuxPhase.FREE && !hidden }
    val isRoot: Boolean get() = synchronized(lock) { root }
 /** Solo tests: ¿hay nonce de root vivo? */
    internal val hasRootNonce: Boolean get() = synchronized(lock) { rootNonce != null }

    private fun snapshot() = LinuxShellState(
        phase = phase,
        user = userName,
        host = host(),
 // arrancando, el cwd guardado (el mismo prompt que parado); si no hay, `~`.
        cwd = (cwd ?: runCatching { prefs.cwd }.getOrNull())?.let { PromptFormat.tildify(it, if (root) "/root" else home) } ?: "~",
        root = root,
        lastExitCode = lastExit,
        queued = queue.size,
        packageInstall = install,
    )

    private fun publish() {
        val s = snapshot()
        runCatching { listener.onState(s) }
    }

    companion object {
 /** Órdenes que suelen pedir una contraseña en la terminal. */
        val SECRET_COMMANDS = setOf("sudo", "su", "passwd", "doas", "login", "ssh", "scp", "sftp", "gpg", "mysql", "psql", "chpasswd", "kinit")

        fun asksSecret(command: String): Boolean {
            val w = command.trim().split(' ', '\t').filter { it.isNotEmpty() }.dropWhile { '=' in it && !it.startsWith("=") }
            val first = w.firstOrNull()?.substringAfterLast('/') ?: return false
            if (first in SECRET_COMMANDS) return true
            return (first == "read" && w.any { it.startsWith("-") && 's' in it }) || command.contains("| sudo") || command.contains("&& sudo")
        }

        private val CSI = Regex("\u001b\\[[0-9;?]*[ -/]*[@-~]")
        private val PASSWORD_TAIL = Regex("(?i)(password|passphrase|contrase\u00f1a|clave)[^\\n]*:\\s*$")
        /** `[S/n]`, `(y/N)?` o `(yes/no/[fingerprint])?` al final de lo que ha escrito el programa. */
        private val CHOICE_TAIL = Regex("[\\[(]\\p{L}{1,8}(/\\[?\\p{L}{1,15}]?){1,3}[])][?:]? *$")
        const val ROOT_WINDOW_MS = 30_000L
        const val HIDDEN_TIMEOUT_MS = 5_000L
 /** El primer arranque en frío de proot puede pasar de 5 s: antes de tiempo se vería el prompt propio de bash. */
        const val START_TIMEOUT_MS = 20_000L
        const val STOP_GRACE_MS = 3_000L
        const val IDLE_CHECK_MS = 5_000L
        const val COMPLETION_TIMEOUT_MS = 2_000L
 /** apt-cache y las funciones de bash-completion pueden tardar algo más en proot. */
        const val LINE_COMPLETION_TIMEOUT_MS = 3_500L
        const val MAX_QUEUE = 16
        const val MAX_QUEUED_CHARS = 4096
        const val MIN_COLS = 20; const val MAX_COLS = 1000; const val DEFAULT_COLS = 80
        const val MIN_ROWS = 5; const val MAX_ROWS = 500
    }
}
