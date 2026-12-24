package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.api.ShellSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/** Base: salida en un canal sin límite (no se pierde nada antes de que la UI empiece a leer). */
abstract class ChannelSession : ShellSession {
    private val channel = Channel<String>(Channel.UNLIMITED)
    private val running = MutableStateFlow(false)

    override val output: Flow<String> = channel.receiveAsFlow()
    override val isRunning: StateFlow<Boolean> = running.asStateFlow()

    protected fun emit(text: String) {
        if (text.isNotEmpty()) channel.trySend(text)
    }

    protected fun setRunning(value: Boolean) {
        running.value = value
        if (!value) channel.close()
    }
}

/** La sesión de bash en proot vista como [ShellSession]. */
class ProotShellSession(
    backend: PtyBackend,
    spec: ProotCommand.Spec,
 /** Se llama al terminar: código, ms vivo y final de la salida (stderr incluido). Devuelve el texto a mostrar. */
    private val onExitReport: (code: Int, millis: Long, tail: String) -> String? = { _, _, _ -> null },
    private val clock: () -> Long = System::currentTimeMillis,
 /** Ve cada trozo de salida antes que la UI (la pasada de alta busca ahí su marca). */
    private val onChunk: ((ProotShellSession, String) -> Unit)? = null,
 /** excepción en los hilos del pty (solo clase y mensaje al log; nunca la salida). */
    private val onError: (Throwable) -> Unit = {},
 /** false = la salida solo va a [onChunk] (la sesión única la filtra); no se acumula en el canal. */
    private val emitOutput: Boolean = true,
 /** algo se escribió en la sesión (reposo de las pestañas). */
    private val onInput: (() -> Unit)? = null,
    private val onEnded: (ProotShellSession) -> Unit,
) : ChannelSession() {
    private val utf8 = Utf8Decoder()
    private val tail = StringBuilder()
    @Volatile private var startedAt = 0L
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "linux-pty-write").apply { isDaemon = true }
    }
    private val session: LinuxSession = LinuxSession(backend, spec, object : LinuxSession.Listener {
        override fun onOutput(bytes: ByteArray, len: Int) {
            try { output(bytes, len) } catch (t: Throwable) { runCatching { onError(t) } }
        }
        private fun output(bytes: ByteArray, len: Int) {
            val text = utf8.decode(bytes, len)
            synchronized(tail) {
                tail.append(text)
                if (tail.length > TAIL_CHARS) tail.delete(0, tail.length - TAIL_CHARS)
            }
            onChunk?.let { f -> runCatching { f(this@ProotShellSession, text) } }
            if (emitOutput) emit(text)
        }
        override fun onExit(code: Int) {
            val ms = clock() - startedAt
 // muerte de proot/bash por señal que nadie pidió → registro local (`crashlog`).
            if (!closing) runCatching { org.nivoshell.penguinshell.core.CrashLog.linuxExit(code, LinuxDiagnostics::signalName) }
            val t = synchronized(tail) { tail.toString() }
 // Nunca se cierra en silencio: si falla, se dice en pantalla.
            runCatching { onExitReport(code, ms, t) }
                .onFailure { e -> runCatching { onError(e) }; emit("\n[Linux ha terminado: código de salida $code; ${LinuxUser.describe(e)}]\n") }
                .getOrNull()?.let { if (emitOutput) emit(it) else onChunk?.let { f -> runCatching { f(this@ProotShellSession, it) } } }
            runCatching { setRunning(false) }
            runCatching { writer.shutdown() }
            try { onEnded(this@ProotShellSession) } catch (e: Throwable) { runCatching { onError(e) } }
        }
    }, { e -> runCatching { onError(e) } })

    fun start(cols: Int, rows: Int) {
        startedAt = clock()
        setRunning(true)
        try { session.start(rows, cols) } catch (e: Throwable) {
            setRunning(false)
            writer.shutdownNow()
            throw e
        }
    }

 /** No bloquea al hilo principal: el pty se escribe en su propio hilo. */
    override fun write(text: String) {
        if (text.isEmpty() || !isRunning.value) return
        onInput?.invoke()
        if ('\r' in text || '\n' in text) GuestProc.touch()
        runCatching { writer.execute { session.write(text) } }
    }

    override fun echoEnabled(): Boolean? = if (isRunning.value) session.echoEnabled() else null

 /** pid de proot (o -1). */
    val pid: Int get() = session.pid

    override fun writeBytes(bytes: ByteArray) {
        if (bytes.isEmpty() || !isRunning.value) return
        onInput?.invoke()
        if (bytes.any { it == '\r'.code.toByte() || it == '\n'.code.toByte() }) GuestProc.touch()
        val copy = bytes.copyOf()
        val ok = runCatching { writer.execute { try { session.writeBytes(copy) } finally { copy.fill(0) } } }.isSuccess
        if (!ok) copy.fill(0)
    }

    override fun resize(cols: Int, rows: Int) {
        runCatching { session.resize(rows, cols) }
    }

    @Volatile private var closing = false

    override fun close() { closing = true; session.terminate() }

    companion object {
        const val TAIL_CHARS = 8 * 1024
    }
}

/**
 * `linux install` / `linux reset`: una «sesión» que solo muestra el progreso y termina sola.
 * Ctrl-C (`\u0003`) o close() la cancelan.
 */
class TaskSession(
    private val name: String,
    private val work: TaskSession.(isCancelled: () -> Boolean) -> Unit,
    private val onCancel: () -> Unit,
    private val onEnded: (TaskSession) -> Unit = {},
) : ChannelSession() {
    @Volatile private var cancelled = false

    fun start() {
        setRunning(true)
        Thread({
            try {
                work { cancelled }
            } catch (e: Throwable) {
                print("$name: " + friendlyError(e))
            } finally {
                setRunning(false)
                onEnded(this)
            }
        }, "linux-task").apply { isDaemon = true }.start()
    }

    fun print(line: String) = emit(line + "\n")

    override fun write(text: String) {
        if (text.contains('\u0003')) cancel()
    }

    override fun resize(cols: Int, rows: Int) = Unit
    override fun close() = cancel()

    private fun cancel() {
        if (cancelled) return
        cancelled = true
        runCatching(onCancel)
    }
}

fun friendlyError(e: Throwable): String = when (e) {
    is SecureDownloader.VerifyException -> "la descarga no pasó la comprobación y se ha borrado"
    is java.net.UnknownHostException -> "sin conexión a internet"
    is java.net.SocketTimeoutException -> "se agotó el tiempo de conexión"
    is java.io.IOException -> if (e.message == "cancelled") "cancelled" else (e.message ?: "error de lectura o escritura")
    else -> e.message ?: e.javaClass.simpleName
}

/**
 * el alta y, al acabar bien, la sesión normal con la orden que escribió el usuario, vistas
 * como una sola sesión (la UI no tiene que repetir nada). [next] se llama fuera del hilo principal.
 */
class ChainSession(first: ShellSession, private val next: () -> ShellSession?) : ShellSession {
    @Volatile private var cur: ShellSession = first
    @Volatile private var closed = false
    @Volatile private var size: Pair<Int, Int>? = null
    private val running = MutableStateFlow(true)
    override val isRunning: StateFlow<Boolean> = running.asStateFlow()

    override val output: Flow<String> = flow {
        try {
            emitAll(first.output)
            val n = if (closed) null else runCatching(next).getOrNull()
            if (n != null) {
                cur = n
                size?.let { (c, r) -> n.resize(c, r) }
                if (closed) n.close()
                emitAll(n.output)
            }
        } finally {
            running.value = false
        }
    }.flowOn(Dispatchers.IO)

    override fun write(text: String) = cur.write(text)
    override fun writeBytes(bytes: ByteArray) = cur.writeBytes(bytes)
    override fun resize(cols: Int, rows: Int) { size = cols to rows; cur.resize(cols, rows) }
    override fun echoEnabled(): Boolean? = cur.echoEnabled()
    override fun close() { closed = true; cur.close() }
}
