// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import org.nivoshell.penguinshell.api.ShellSession
import java.io.File
import java.io.FileDescriptor

/**
 * Plays what Xfce writes to a private FIFO. PulseAudio is optional in Debian
 * and suspends its output when nothing plays, so silence costs no work here.
 * Playback only, there is no path from the microphone to the guest.
 */
internal object DesktopAudio {
    const val PIPE = "audio.pcm"
    const val RATE = 48_000
    private const val FRAME_BYTES = 4 // Signed 16-bit stereo, as set in sound-xfce.
    // About 85 ms. Enough to survive a busy phone, short enough to match a video.
    private const val PIPE_BYTES = 16 * 1024
    private const val F_SETPIPE_SZ = 1031
    private const val IDLE_MS = 700

    private class Player(val session: ShellSession, val pipe: File) : Thread("Xfce-audio") {
        @Volatile var stopped = false
        override fun run() {
            while (alive()) {
                val fd = runCatching { open() }.getOrNull()
                if (fd == null) { nap(); continue }
                try { play(fd) } catch (_: Exception) { nap() } finally { runCatching { Os.close(fd) } }
            }
        }

        private fun alive() = !stopped && session.isRunning.value
        private fun nap() { try { sleep(3000) } catch (_: InterruptedException) { } }

        private fun open(): FileDescriptor? {
            val fd = Os.open(pipe.path, OsConstants.O_RDONLY or OsConstants.O_NONBLOCK or
                OsConstants.O_NOFOLLOW or OsConstants.O_CLOEXEC, 0)
            if (OsConstants.S_ISFIFO(Os.fstat(fd).st_mode)) return fd
            Os.close(fd)
            return null
        }

        private fun play(fd: FileDescriptor) {
            val poll = arrayOf(StructPollfd().apply { this.fd = fd; events = OsConstants.POLLIN.toShort() })
            val block = ByteArray(PIPE_BYTES / 4)
            var track: AudioTrack? = null
            var held = 0
            // Whatever waited here while nobody listened is no longer current.
            while (Os.poll(poll, 0) > 0 && poll[0].revents.toInt() and OsConstants.POLLIN != 0)
                if (Os.read(fd, block, 0, block.size) <= 0) return
            // Linux refuses to shrink a pipe that still holds more than this.
            if (Build.VERSION.SDK_INT >= 30) runCatching { Os.fcntlInt(fd, F_SETPIPE_SZ, PIPE_BYTES) }
            try {
                while (alive()) {
                    val ready = Os.poll(poll, if (track == null) 5000 else IDLE_MS)
                    if (ready == 0) { track?.release(); track = null; continue }
                    val n = if (poll[0].revents.toInt() and OsConstants.POLLIN != 0)
                        Os.read(fd, block, held, block.size - held) else 0
                    if (n <= 0) return // The writer closed the pipe.
                    val filled = held + n
                    val whole = filled - filled % FRAME_BYTES
                    val out = track ?: speaker().also { track = it; it.play() }
                    var at = 0
                    while (at < whole && alive()) {
                        val written = out.write(block, at, whole - at)
                        check(written > 0) // Reopen later, never in a busy loop.
                        at += written
                    }
                    held = filled - whole
                    if (held > 0) block.copyInto(block, 0, whole, filled)
                }
            } finally { track?.release() }
        }

        private fun speaker(): AudioTrack {
            val format = AudioFormat.Builder().setSampleRate(RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
            val least = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            return AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(format)
                .setBufferSizeInBytes(maxOf(least, RATE * FRAME_BYTES / 20))
                .setTransferMode(AudioTrack.MODE_STREAM).build()
        }
    }

    private var player: Player? = null

    /** Follows the session, not the visible screen, so music survives a trip to the terminal. */
    @Synchronized
    fun update(session: ShellSession?, dir: File, enabled: Boolean) {
        val current = player
        if (enabled && session != null && current?.session === session && !current.stopped && current.isAlive) return
        current?.let { it.stopped = true; it.interrupt() }
        player = if (enabled && session != null && session.isRunning.value)
            Player(session, File(dir, PIPE)).apply { isDaemon = true; start() } else null
    }
}
