// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.FileDescriptor
import java.net.URI

/**
 * Web links from programs in Debian. Anything in Debian can write here, so a
 * line is only a suggestion: it must be a plain web address, and the user
 * always sees it and decides before Android opens it.
 */
internal object DesktopLinks {
    const val PIPE = "links"
    private const val MAX = 2000

    /** The address to offer, or null when it is not an ordinary web link. */
    fun parse(line: String): String? {
        if (line.length !in 10..MAX || line.any { it !in '!'..'~' }) return null
        val uri = runCatching { URI(line) }.getOrNull() ?: return null
        val web = uri.scheme.equals("https", true) || uri.scheme.equals("http", true)
        // "https://bank.example@other.example" is written to look like another site.
        return line.takeIf { web && !uri.host.isNullOrEmpty() && uri.rawUserInfo == null }
    }

    fun host(url: String): String = runCatching { URI(url).host }.getOrNull().orEmpty()

    /** Splits what a pipe delivers in arbitrary pieces. Endless lines are dropped. */
    class Lines {
        private val line = StringBuilder()
        private var skip = false
        fun feed(bytes: ByteArray, count: Int, each: (String) -> Unit) {
            for (i in 0 until count) {
                val c = (bytes[i].toInt() and 0xff).toChar()
                when {
                    c == '\n' -> { if (!skip && line.isNotEmpty()) each(line.toString()); line.clear(); skip = false }
                    line.length >= MAX -> { skip = true; line.clear() }
                    !skip -> line.append(c)
                }
            }
        }
    }

    private fun open(pipe: File): FileDescriptor? {
        // Also open for writing, so that poll sleeps until there is a link
        // instead of returning at once after the first program closes its end.
        val fd = Os.open(pipe.path, OsConstants.O_RDWR or OsConstants.O_NONBLOCK or
            OsConstants.O_NOFOLLOW or OsConstants.O_CLOEXEC, 0)
        if (OsConstants.S_ISFIFO(Os.fstat(fd).st_mode)) return fd
        Os.close(fd)
        return null
    }

    /** Sleeps without timers. Collect it only while the desktop is on screen. */
    fun flow(dir: File): Flow<String> = callbackFlow {
        val fd = runCatching { open(File(dir, PIPE)) }.getOrNull()
        val gate = Any()
        var done = fd == null
        val reader = if (fd == null) null else Thread({
            try {
                val block = ByteArray(4096)
                val poll = arrayOf(StructPollfd().apply { this.fd = fd; events = OsConstants.POLLIN.toShort() })
                // A link requested while nobody looked is no longer expected.
                while (Os.poll(poll, 0) > 0) Os.read(fd, block, 0, block.size)
                val lines = Lines()
                while (synchronized(gate) { !done }) {
                    if (Os.poll(poll, -1) <= 0) continue
                    lines.feed(block, Os.read(fd, block, 0, block.size)) { line -> parse(line)?.let { trySend(it) } }
                }
            } catch (_: Exception) {
            } finally { synchronized(gate) { done = true; runCatching { Os.close(fd) } } }
        }, "Xfce-links").apply { isDaemon = true; start() }
        awaitClose {
            // Wake the reader with an empty line. It closes its own descriptor.
            if (reader != null) synchronized(gate) {
                if (!done) { done = true; runCatching { Os.write(fd, byteArrayOf(10), 0, 1) } }
            }
        }
    }.flowOn(Dispatchers.IO)
}
