// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import org.nivoshell.penguinshell.api.HomeEntry
import org.nivoshell.penguinshell.api.HomeListing
import org.nivoshell.penguinshell.ui.AppDependencies

/** Bind a single picker result to its original directory and direction, never to a later selection. */
internal class ExchangePicker {
    class Request(val folder: HomeListing, val source: HomeEntry?)
    private var request by mutableStateOf<Request?>(null)
    val active get() = request != null

    fun start(folder: HomeListing?, source: HomeEntry?): Boolean {
        if (active || folder == null || source != null && (source.folder || source !in folder.entries)) return false
        request = Request(folder, source)
        return true
    }

    fun finish(current: HomeListing?, export: Boolean, cancelled: Boolean): Request? {
        val pick = request ?: return null
        if (export != (pick.source != null)) return null
        request = null
        return pick.takeIf { !cancelled && current === it.folder }
    }
}

/** Suggest the Debian filename and MIME type, leaving the final destination to Android. */
internal object SaveInAndroid : ActivityResultContracts.CreateDocument("application/octet-stream") {
    override fun createIntent(context: Context, input: String): Intent =
        super.createIntent(context, input).apply {
            putExtra(Intent.EXTRA_LOCAL_ONLY, true)
            val extension = input.substringAfterLast('.', "").lowercase()
            // Some system MIME tables are incomplete. Both lookups use the extension only.
            type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                ?: java.net.URLConnection.guessContentTypeFromName("file.$extension")
                ?: "application/octet-stream"
        }
}

/** Only a system picker can supply a document. Keep the grant scoped to the current operation. */
internal class ExchangeCopy(val folder: HomeListing, val entry: HomeEntry?, private val uri: Uri?) : DocumentOperation() {
    val outgoing = entry != null && uri != null
    val hashing = uri == null

    suspend fun perform(resolver: ContentResolver): String = performIO { check ->
        var length = entry?.size ?: -1L
        fun update(bytes: Long) {
            check()
            publish(bytes, length)
        }
        update(0)
        when {
            entry == null -> withSource(resolver, requireNotNull(uri), check) { name, input, size ->
                length = size
                AppDependencies.linuxProvider.withDocuments { home ->
                    // Keep the original name validation in HomeExchange. Never interpret a URI as a filename.
                    home.save(folder, name ?: "archivo", input, size, ::update)
                }
            }
            uri != null -> {
                require(uri.scheme == ContentResolver.SCHEME_CONTENT && !uri.authority.isNullOrBlank())
                // ACTION_CREATE_DOCUMENT supplies a fresh destination. Support streaming providers,
                // but never write into a subsection or accept trailing bytes from an existing file.
                val fd = resolver.openAssetFileDescriptor(uri, "w", signal) ?: throw IOException()
                fd.use {
                    val descriptor = fd.parcelFileDescriptor
                    if (fd.startOffset != 0L || descriptor.statSize > 0) throw IOException()
                    fd.createOutputStream().use { output ->
                        stream.set(output)
                        try {
                            check()
                            AppDependencies.linuxProvider.withDocuments { home ->
                                home.send(folder, entry, output, ::update)
                            }
                            check()
                            val written = descriptor.statSize
                            if (written >= 0 && written != entry.size) throw IOException()
                        } catch (e: Exception) {
                            // A reliable provider can discard an interrupted write.
                            runCatching { descriptor.closeWithError("Incomplete document") }
                            throw e
                        }
                    }
                }
                entry.name
            }
            else -> hash(entry, ::update)
        }
    }

    private fun hash(file: HomeEntry, tick: (Long) -> Unit): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val sink = object : OutputStream() {
            override fun write(b: Int) = digest.update(b.toByte())
            override fun write(b: ByteArray, off: Int, len: Int) = digest.update(b, off, len)
        }
        AppDependencies.linuxProvider.withDocuments { it.send(folder, file, sink, tick) }
        return IntegrityModel.sha256Hex(digest.digest())
    }
}

/** A single escaped shell argument, never executed by the launcher. */
internal fun homeArgument(path: List<HomeEntry>, item: HomeEntry): String =
    "~/'" + (path + item).joinToString("/") { it.name }.replace("'", "'\\''") + "'"
