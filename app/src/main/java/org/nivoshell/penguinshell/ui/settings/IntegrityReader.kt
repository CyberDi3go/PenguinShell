// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.CancellationSignal
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.activity.result.contract.ActivityResultContracts
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

internal object IntegrityDocument : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

internal data class IntegrityFile(val name: String?, val digest: IntegrityDigest, val fromDebian: Boolean = false)
internal data class IntegrityProgress(val bytes: Long = 0, val size: Long = -1)

/** A single operation on a user-selected document. Never store a URI or derive a path. */
internal abstract class DocumentOperation {
    protected val signal = CancellationSignal()
    protected val stream = AtomicReference<Closeable?>()
    private val stopped = AtomicBoolean()
    private var lastProgress = 0L
    val progress = MutableStateFlow(IntegrityProgress())

    fun cancel() {
        if (!stopped.compareAndSet(false, true)) return
        // Both provider cancellation and closing a pipe can block the main thread.
        Dispatchers.IO.asExecutor().execute {
            runCatching { signal.cancel() }
            runCatching { stream.getAndSet(null)?.close() }
        }
    }

    protected suspend fun <T> performIO(block: (() -> Unit) -> T): T = withContext(Dispatchers.IO) {
        fun checkReading() {
            ensureActive()
            if (stopped.get()) throw CancellationException()
        }
        checkReading()
        try {
            block(::checkReading)
        } catch (e: Exception) {
            // Interruption can surface as an IOException from the closed stream.
            checkReading()
            throw e
        } finally {
            stream.set(null)
        }
    }

    protected fun publish(bytes: Long, size: Long) {
        val now = SystemClock.elapsedRealtime()
        if (bytes == 0L || bytes == size || now - lastProgress >= 100L) {
            progress.value = IntegrityProgress(bytes, size)
            lastProgress = now
        }
    }

    protected fun <T> withSource(
        resolver: ContentResolver, uri: Uri, check: () -> Unit,
        read: (String?, InputStream, Long) -> T
    ): T {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT && !uri.authority.isNullOrBlank())
        var name: String? = null
        var hint = -1L
        try {
            val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
            resolver.query(uri, columns, null, null, null, signal)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val title = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (title >= 0) name = cursor.getString(title)
                    val length = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (length >= 0 && !cursor.isNull(length)) hint = cursor.getLong(length).coerceAtLeast(-1)
                }
            }
        } catch (_: RuntimeException) {
            // Optional metadata. A provider may expose just the content stream.
        }
        check()
        val asset = resolver.openAssetFileDescriptor(uri, "r", signal) ?: throw IOException()
        asset.use {
            // A pipe can have no stat size. A declared length still lets us reject a short read.
            val size = asset.length.takeIf { it >= 0 } ?: hint
            publish(0, size)
            asset.createInputStream().use { input ->
                stream.set(input)
                check()
                return read(name, input, size)
            }
        }
    }
}

internal class IntegrityReader : DocumentOperation() {
    suspend fun read(resolver: ContentResolver, uri: Uri): IntegrityFile = performIO { check ->
        withSource(resolver, uri, check) { name, input, size ->
            val digest = IntegrityModel.digest(input, size, check) { publish(it, size) }
            IntegrityFile(IntegrityModel.label(name), digest)
        }
    }

    suspend fun reference(resolver: ContentResolver, uri: Uri): String = performIO { check ->
        withSource(resolver, uri, check) { _, input, size ->
            IntegrityModel.readReference(input, size, check)
        }
    }
}
