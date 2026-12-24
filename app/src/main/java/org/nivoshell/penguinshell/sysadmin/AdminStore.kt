// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.sysadmin

import android.content.Context
import android.net.DnsResolver
import android.os.CancellationSignal
import org.nivoshell.penguinshell.core.PrivateFile
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Servidores y órdenes guardadas. Dos ficheros privados de la app, fuera de las copias de Android.
 * Un fichero que no se entiende no se sobrescribe nunca: se avisa y se deja como está.
 */
class AdminStore(private val dir: File) {
    data class State(val servers: ServerBook = ServerBook(), val snippets: SnippetBook = SnippetBook(), val problem: String? = null)

    private val serverFile = File(dir, "servidores.txt")
    private val snippetFile = File(dir, "ordenes.txt")
    private var serversOk = true
    private var snippetsOk = true
    private val current: MutableStateFlow<State>
    val state: StateFlow<State> get() = current.asStateFlow()

    init {
        val servers = read(serverFile) { ServerBook.decode(it) } ?: run { serversOk = false; ServerBook() }
        val snippets = read(snippetFile) { SnippetBook.decode(it) } ?: run { snippetsOk = false; SnippetBook() }
        current = MutableStateFlow(State(servers, snippets, if (serversOk && snippetsOk) null else UNREADABLE))
    }

    /** null = existe pero no se entiende. */
    private inline fun <reified T : Any> read(file: File, decode: (String) -> T?): T? {
        if (!java.nio.file.Files.exists(file.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS))
            return decode(if (T::class == ServerBook::class) ServerBook.HEADER else SnippetBook.HEADER)
        return PrivateFile.read(file, MAX_BYTES)?.let { decode(String(it, Charsets.UTF_8)) }
    }

    /** Devuelve el motivo si no se pudo guardar; entonces nada cambia. */
    @Synchronized
    fun servers(change: (ServerBook) -> Pair<ServerBook, String?>): String? {
        if (!serversOk) return UNREADABLE
        val (next, why) = change(current.value.servers)
        if (why != null) return why
        if (!PrivateFile.writeAtomic(serverFile, next.encode().toByteArray())) return NOT_SAVED
        current.value = current.value.copy(servers = next)
        return null
    }

    @Synchronized
    fun snippets(change: (SnippetBook) -> Pair<SnippetBook, String?>): String? {
        if (!snippetsOk) return UNREADABLE
        val (next, why) = change(current.value.snippets)
        if (why != null) return why
        if (!PrivateFile.writeAtomic(snippetFile, next.encode().toByteArray())) return NOT_SAVED
        current.value = current.value.copy(snippets = next)
        return null
    }

    companion object {
        private const val MAX_BYTES = 1024L * 1024
        const val UNREADABLE = "No se han podido leer los datos guardados. No se cambiará nada."
        const val NOT_SAVED = "No se ha podido guardar. Comprueba el espacio libre."

        @Volatile private var instance: AdminStore? = null
        /** Lee del disco la primera vez: llamar fuera del hilo principal. */
        fun get(context: Context): AdminStore = instance ?: synchronized(this) {
            instance ?: AdminStore(File(context.applicationContext.noBackupFilesDir, "sysadmin")).also { instance = it }
        }
    }
}

/** Pregunta al DNS que use el móvil en este momento (Wi-Fi, datos, VPN o DNS privado). */
object AndroidDns {
    fun query(name: String, type: DnsWire.Type): ByteArray? {
        val done = CompletableFuture<ByteArray?>()
        val cancel = CancellationSignal()
        return try {
            DnsResolver.getInstance().rawQuery(null, name, DnsResolver.CLASS_IN, type.code, DnsResolver.FLAG_EMPTY,
                { it.run() }, cancel, object : DnsResolver.Callback<ByteArray> {
                    override fun onAnswer(answer: ByteArray, rcode: Int) { done.complete(answer) }
                    override fun onError(error: DnsResolver.DnsException) { done.complete(null) }
                })
            done.get(6, TimeUnit.SECONDS)
        } catch (_: Exception) {
            cancel.cancel()
            null
        }
    }
}
