package io.github.cyberdi3go.penguinshell.full.linux

import java.io.InputStream
import java.io.OutputStream

/** Proceso en un pty real. La implementación nativa la pone BUILD (libtlpty.so). */
interface PtyProcess {
    val input: InputStream
    val output: OutputStream
    fun resize(rows: Int, cols: Int)
 /** Bloquea hasta que termina. Código de salida, o 128 + señal. */
    fun waitFor(): Int
    fun signal(sig: Int)
    fun close()
 /** Eco del pty; null = no se sabe. */
    fun echoEnabled(): Boolean? = null
 /** pid del proceso hijo (proot); -1 si no se sabe. */
    val pid: Int get() = -1
}

fun interface PtyBackend {
    fun spawn(spec: ProotCommand.Spec, rows: Int, cols: Int): PtyProcess
}
