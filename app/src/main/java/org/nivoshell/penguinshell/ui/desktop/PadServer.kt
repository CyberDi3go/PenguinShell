// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import android.net.LocalServerSocket
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Process
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import java.io.File
import java.io.FileDescriptor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Offers each controller to Debian as a private Unix socket that packaging/pad.c
 * presents as /dev/input/eventN. Only programs of this app can reach the folder.
 * One thread, asleep unless a game connects or asks for vibration.
 */
internal class PadServer(private val dir: File, private val news: () -> Unit, private val rumble: (slot: Int, Rumble) -> Unit) {
    private class Slot(val number: Int, val file: File) {
        val state = PadState()
        var bound: LocalSocket? = null
        var server: LocalServerSocket? = null
    }
    private class Client(val slot: Slot, val socket: LocalSocket) {
        val fd: FileDescriptor = socket.fileDescriptor
        val message: ByteBuffer = ByteBuffer.allocate(PadState.EVENT_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        val rumble = Rumble()
        /** A game that stopped reading gets the whole state once it is back. */
        var behind = true
        /** The test of the panel, not a program of the user. */
        @Volatile var test = false
        val program: String? by lazy { runCatching {
            File("/proc/${socket.peerCredentials.pid}/comm").readText().trim().takeIf { it.isNotEmpty() } }.getOrNull() }
    }

    private val slots = arrayOfNulls<Slot>(MOST)
    private val clients = CopyOnWriteArrayList<Client>()
    private val changes = PadState.buffer()
    private val whole = PadState.buffer()
    private val wake: Array<FileDescriptor> = Os.pipe()
    @Volatile private var closed = false
    private val thread = Thread(::serve, "Xfce-pads").apply { isDaemon = true; start() }

    /** A program has a controller open, so buttons belong to it and not to the desktop. */
    val playing get() = clients.any { !it.test }
    fun users(): List<String> = clients.filter { !it.test }.mapNotNull { it.program }.distinct()

    /** The test in Debian received what the app sent. */
    @Volatile var answered = false
        private set
    @Volatile private var testing = false
    fun test(on: Boolean) {
        testing = on
        answered = false
        // The program ends by itself when its connection does.
        if (!on) for (client in clients) if (client.test) runCatching { client.socket.shutdownOutput() }
    }

    /** First free number, or -1 when all of them are taken. */
    @Synchronized
    fun connect(): Int {
        val n = slots.indexOfFirst { it == null }
        if (closed || n < 0) return -1
        val slot = Slot(n, File(dir, "event$n"))
        return try {
            Files.deleteIfExists(slot.file.toPath())
            val bound = LocalSocket().also { slot.bound = it }
            bound.bind(LocalSocketAddress(slot.file.path, LocalSocketAddress.Namespace.FILESYSTEM))
            slot.server = LocalServerSocket(bound.fileDescriptor) // This listens.
            // Games watch the folder. The change of mode tells them that it is ready.
            Os.chmod(slot.file.path, 0x180) // 0600
            slots[n] = slot
            poke()
            n
        } catch (_: Exception) { drop(slot); -1 }
    }

    /** Programs notice that the file is gone. Their connection stays quiet until they close it:
     * some never expect the end of a controller and would read it forever. */
    @Synchronized
    fun disconnect(number: Int) {
        val slot = slots.getOrNull(number) ?: return
        slot.state.clear()
        send(slot)
        slots[number] = null
        drop(slot)
        poke()
    }

    private fun drop(slot: Slot) {
        runCatching { Files.deleteIfExists(slot.file.toPath()) }
        runCatching { slot.server?.close() }
        runCatching { slot.bound?.close() }
        slot.server = null
    }

    @Synchronized
    fun update(number: Int, state: PadState) {
        val slot = slots.getOrNull(number) ?: return
        if (slot.state.same(state)) return
        PadState.encode(slot.state, state, System.currentTimeMillis(), changes)
        slot.state.copyFrom(state)
        send(slot, changes)
    }

    private fun send(slot: Slot, news: ByteBuffer? = null) {
        var complete = false
        for (client in clients) {
            if (client.slot !== slot) continue
            val bytes = if (news != null && !client.behind) news else {
                if (!complete) { PadState.encode(null, slot.state, System.currentTimeMillis(), whole); complete = true }
                whole
            }
            // The kernel takes a message this small whole or not at all.
            client.behind = try {
                Os.sendto(client.fd, bytes.array(), 0, bytes.limit(), DONT_WAIT, null, 0) != bytes.limit()
            } catch (_: ErrnoException) { true } catch (_: java.io.IOException) { true }
        }
    }

    private fun poke() { runCatching { Os.write(wake[1], ByteArray(1), 0, 1) } }

    private fun serve() {
        try {
            while (!closed) {
                val open = synchronized(this) { slots.filterNotNull().mapNotNull { s -> s.server?.fileDescriptor?.let { s to it } } }
                val readers = clients.toList()
                fun watch(fd: FileDescriptor) = StructPollfd().apply { this.fd = fd; events = OsConstants.POLLIN.toShort() }
                val polls = (listOf(watch(wake[0])) + open.map { watch(it.second) } + readers.map { watch(it.fd) }).toTypedArray()
                try { Os.poll(polls, -1) } catch (e: ErrnoException) {
                    if (e.errno == OsConstants.EINTR) continue
                    throw e
                }
                fun ready(i: Int) = polls[i].revents.toInt() != 0
                if (ready(0)) Os.read(wake[0], ByteArray(16), 0, 16)
                open.forEachIndexed { i, (slot, _) -> if (ready(1 + i)) accept(slot) }
                readers.forEachIndexed { i, client -> if (ready(1 + open.size + i) && !read(client)) leave(client) }
            }
        } catch (_: Exception) {
            // A socket closed under poll while the session ends.
        } finally { shut() }
    }

    private fun accept(slot: Slot) = synchronized(this) {
        val server = slot.server ?: return@synchronized
        val socket = try { server.accept() } catch (_: Exception) { return@synchronized }
        val ours = runCatching { socket.peerCredentials.uid == Process.myUid() }.getOrDefault(false)
        if (!ours || clients.size >= MOST_CLIENTS) { runCatching { socket.close() }; return@synchronized }
        clients += Client(slot, socket)
        send(slot)
        news()
    }

    private fun read(client: Client): Boolean {
        val m = client.message
        val n = try { Os.read(client.fd, m.array(), m.position(), m.remaining()) } catch (_: Exception) { return false }
        if (n <= 0) return false
        m.position(m.position() + n)
        if (m.hasRemaining()) return true
        if (m.getShort(16).toInt() == Rumble.EV_TEST) {
            client.test = true
            if (!testing) runCatching { client.socket.shutdownOutput() }
            else if (m.getInt(20) == 1) answered = true
            news()
        } else if (client.rumble.accept(m)) rumble(client.slot.number, client.rumble)
        m.clear()
        return true
    }

    private fun leave(client: Client) {
        clients -= client
        runCatching { client.socket.close() }
        if (client.rumble.strong != 0 || client.rumble.weak != 0) rumble(client.slot.number, Rumble())
        news()
    }

    fun close() { closed = true; poke() }

    @Synchronized
    private fun shut() {
        closed = true
        for (i in slots.indices) { slots[i]?.let(::drop); slots[i] = null }
        clients.forEach { runCatching { it.socket.close() } }
        clients.clear()
        wake.forEach { runCatching { Os.close(it) } }
    }

    companion object {
        const val FOLDER = "input"
        const val MOST = 4
        private const val MOST_CLIENTS = 24
        private const val DONT_WAIT = 0x40 or 0x4000 // MSG_DONTWAIT | MSG_NOSIGNAL
    }
}
