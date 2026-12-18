// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui

import java.io.InterruptedIOException
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicReference

/** One writer. Report only completed writes, never uncompressed size or file names. */
internal class ArchiveProgress {
    private enum class State { WRITING, CANCELLED, FINISHED }
    private val state = AtomicReference(State.WRITING)
    @Volatile var bytes = 0L
        private set
    val cancelled get() = state.get() == State.CANCELLED
    fun cancel() = state.compareAndSet(State.WRITING, State.CANCELLED)
    fun finish() = state.compareAndSet(State.WRITING, State.FINISHED)

    fun checkActive() {
        if (state.get() != State.WRITING) throw InterruptedIOException()
    }

    // The provider stream belongs to the caller, including final close and its errors.
    fun counting(destination: OutputStream): OutputStream = object : OutputStream() {
        override fun write(value: Int) {
            checkActive()
            destination.write(value)
            bytes++
        }

        override fun write(data: ByteArray, off: Int, len: Int) {
            checkActive()
            destination.write(data, off, len)
            bytes += len
        }

        override fun flush() {
            checkActive()
            destination.flush()
        }
    }
}

/** Storage exceptions can contain private paths. Use only a fixed, actionable description. */
internal enum class ExportStep {
    PREPARING, DESTINATION, ARCHIVE;

    fun failure(cause: Exception): String {
        if (this == PREPARING) return "No se pudieron preparar los ajustes. Vuelve a abrir la aplicación e inténtalo otra vez."
        val tip = when {
            this == DESTINATION -> "Comprueba el espacio libre o elige otra ubicación."
            cause is java.nio.file.AccessDeniedException ->
                "Android no permite leer un archivo o enlace de Debian. Revisa los permisos de lectura."
            cause is SecurityException ->
                "Comprueba los permisos de lectura y el acceso al destino."
            cause is org.nivoshell.penguinshell.core.BackupRules.Violation ->
                "Comprueba los límites de la copia y vuelve a intentarlo sin modificar los archivos."
            cause is UnsupportedOperationException -> "El sistema de archivos no admite esta operación."
            else -> "Guarda los documentos, cierra las sesiones y comprueba el espacio libre."
        }
        return "Copia incompleta. Descarta el archivo de destino. $tip"
    }
}
