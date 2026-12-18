package io.github.cyberdi3go.penguinshell.full.linux

import java.io.IOException

/** Una sesión de bash dentro de proot. Hilos propios para leer y para esperar el final. */
class LinuxSession(
    private val backend: PtyBackend,
    private val spec: ProotCommand.Spec,
    private val listener: Listener,
 /** error interno de un hilo (nunca lleva la salida ni lo escrito al pty). */
    private val onError: (Throwable) -> Unit = {},
) {
    interface Listener {
        fun onOutput(bytes: ByteArray, len: Int)
        fun onExit(code: Int)
    }

    @Volatile private var proc: PtyProcess? = null
    @Volatile var isRunning = false; private set

    fun start(rows: Int, cols: Int) {
        check(proc == null) { "already started" }
        val p = backend.spawn(spec, rows.coerceIn(5, 500), cols.coerceIn(20, 1000))
        proc = p
        isRunning = true
        val reader = Thread({
            val buf = ByteArray(16 * 1024)
            try {
                while (true) {
                    val n = p.input.read(buf)
                    if (n < 0) break
                    if (n > 0) listener.onOutput(buf, n)
                }
            } catch (_: IOException) {
            } catch (t: Throwable) {
                runCatching { onError(t) }
            }
        }, "linux-pty-read")
        reader.isDaemon = true
        reader.start()
        val waiter = Thread({
            val code = try { p.waitFor() } catch (_: Throwable) { -1 }
            try { reader.join(1000) } catch (_: Throwable) { }
            isRunning = false
            try { p.close() } catch (_: Throwable) { }
            proc = null
            try { listener.onExit(code) } catch (t: Throwable) { runCatching { onError(t) } }
        }, "linux-pty-wait")
        waiter.isDaemon = true
        waiter.start()
    }

    fun write(text: String) = writeBytes(text.toByteArray(Charsets.UTF_8))

    fun writeBytes(b: ByteArray) {
        val p = proc ?: return
        try { p.output.write(b); p.output.flush() } catch (_: IOException) { }
    }

    fun echoEnabled(): Boolean? = proc?.echoEnabled()

 /** pid de proot (o -1). */
    val pid: Int get() = proc?.pid ?: -1

    fun interrupt() = writeBytes(byteArrayOf(0x03))
    fun tab(pending: String) = write(pending + "\t")
    fun resize(rows: Int, cols: Int) { proc?.resize(rows.coerceIn(5, 500), cols.coerceIn(20, 1000)) }

 /** «Cerrar Linux»: SIGHUP al grupo y, si no basta, SIGKILL. */
    fun terminate() {
        val p = proc ?: return
        p.signal(SIGHUP)
        Thread({
            Thread.sleep(2000)
            if (proc === p) p.signal(SIGKILL)
        }, "linux-pty-kill").apply { isDaemon = true }.start()
    }

    companion object {
        const val SIGHUP = 1
        const val SIGKILL = 9
    }
}
